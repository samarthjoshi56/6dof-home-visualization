import json
import subprocess
from pathlib import Path

class PipelineError(RuntimeError):
    pass

def run(args: list[str]) -> None:
    result = subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if result.returncode:
        raise PipelineError("Command failed: " + " ".join(args) + "\\n" + result.stdout[-10000:])

def reconstruct(root: Path, progress) -> Path:
    images = root / "input" / "images"
    frames = [p for p in images.iterdir() if p.suffix.lower() in {".jpg",".jpeg",".png"}]
    if len(frames) < 12:
        raise PipelineError("At least 12 images are required.")
    database, sparse, dense = root/"database.db", root/"sparse", root/"dense"
    sparse.mkdir(exist_ok=True)
    progress("FEATURES",8,"Extracting visual features")
    run(["colmap","feature_extractor","--database_path",str(database),"--image_path",str(images),
         "--ImageReader.single_camera","1","--FeatureExtraction.use_gpu","0"])
    progress("MATCHING",18,"Matching overlapping images")
    run(["colmap","exhaustive_matcher","--database_path",str(database),"--FeatureMatching.use_gpu","0"])
    progress("POSES",35,"Estimating camera poses and sparse geometry")
    run(["colmap","mapper","--database_path",str(database),"--image_path",str(images),"--output_path",str(sparse)])
    models=sorted([p for p in sparse.iterdir() if p.is_dir()])
    if not models: raise PipelineError("No images registered. Capture more overlap and avoid blank or reflective walls.")
    sparse_text=root/"sparse_text"
    run(["colmap","model_converter","--input_path",str(models[0]),"--output_path",str(sparse_text),"--output_type","TXT"])
    image_lines=(sparse_text/"images.txt").read_text(errors="replace").splitlines()
    registered=sum(1 for line in image_lines if len(line.split())>=10 and line.split()[0].isdigit())
    required=max(8,int(len(frames)*0.5))
    if registered<required:
        raise PipelineError(f"Only {registered}/{len(frames)} images registered; at least {required} are required. Capture more overlap and avoid blur.")
    point_lines=(sparse_text/"points3D.txt").read_text(errors="replace").splitlines()
    sparse_points=sum(1 for line in point_lines if len(line.split())>=8 and line.split()[0].isdigit())
    if sparse_points<100:
        raise PipelineError(f"Sparse reconstruction is weak ({sparse_points} points). Capture more textured surfaces with overlap.")
    progress("DENSE",48,"Computing dense depth and normal maps")
    run(["colmap","image_undistorter","--image_path",str(images),"--input_path",str(models[0]),
         "--output_path",str(dense),"--output_type","COLMAP","--max_image_size","2400"])
    run(["colmap","patch_match_stereo","--workspace_path",str(dense),"--workspace_format","COLMAP",
         "--PatchMatchStereo.geom_consistency","true"])
    run(["colmap","stereo_fusion","--workspace_path",str(dense),"--workspace_format","COLMAP",
         "--input_type","geometric","--output_path",str(dense/"fused.ply")])
    progress("MESH",65,"Reconstructing surface mesh")
    run(["colmap","poisson_mesher","--input_path",str(dense/"fused.ply"),
         "--output_path",str(dense/"meshed-poisson.ply")])
    run(["colmap","mesh_simplifier","--input_path",str(dense/"meshed-poisson.ply"),
         "--output_path",str(dense/"meshed-simplified.ply"),"--MeshSimplification.target_face_ratio","0.35"])
    progress("TEXTURE",78,"Projecting source photographs into a UV texture atlas")
    textured=dense/"textured"
    run(["colmap","mesh_texturer","--workspace_path",str(dense),
         "--input_path",str(dense/"meshed-simplified.ply"),"--output_path",str(textured)])
    progress("EXPORT",88,"Packing textured GLB and collision triangles")
    try:
        import numpy as np
        import trimesh
        from PIL import Image
        from trimesh.visual.texture import TextureVisuals
        from trimesh.visual.material import PBRMaterial
    except ImportError as exc:
        raise PipelineError("Install reconstruction packages from requirements-reconstruction.txt") from exc
    mesh_file=textured/"mesh.ply"
    texture_file=textured/"texture.png"
    if not mesh_file.is_file() or not texture_file.is_file():
        raise PipelineError("COLMAP did not produce mesh.ply and texture.png. Check mesh_texturer support in this COLMAP build.")
    mesh=trimesh.load(mesh_file,force="mesh",process=False)
    uv=getattr(mesh.visual,"uv",None)
    if uv is None or len(uv)!=len(mesh.vertices):
        raise PipelineError("Textured mesh has no valid per-vertex UV coordinates.")
    image=Image.open(texture_file).convert("RGBA")
    material=PBRMaterial(name="PhotogrammetryTexture",baseColorTexture=image,metallicFactor=0.0,roughnessFactor=1.0)
    mesh.visual=TextureVisuals(uv=uv,material=material)
    bounds=mesh.bounds
    center=(bounds[0]+bounds[1])*0.5
    extent=float(np.max(bounds[1]-bounds[0]))
    if not np.isfinite(extent) or extent<=1e-8: raise PipelineError("Reconstructed mesh has invalid dimensions.")
    normalization=2.0/extent
    transform=np.eye(4)
    transform[:3,:3]*=normalization
    transform[:3,3]=-center*normalization
    mesh.apply_transform(transform)
    mesh.export(root/"model.glb",file_type="glb")
    # Keep a local triangle collision surface in the same normalized coordinate frame.
    # Decimate collision data independently to keep mobile CPU and memory use bounded.
    collision=mesh.copy()
    if len(collision.faces)>80000:
        collision=collision.simplify_quadric_decimation(face_count=80000)
    triangles=np.asarray(collision.triangles,dtype="<f4")
    (root/"collision.bin").write_bytes(triangles.tobytes())
    quality={
        "input_images":len(frames),
        "registered_images":registered,
        "registration_ratio":registered/len(frames),
        "sparse_points":sparse_points,
        "mesh_vertices":int(len(mesh.vertices)),
        "mesh_faces":int(len(mesh.faces)),
        "texture_width":int(image.width),
        "texture_height":int(image.height),
        "collision_triangles":int(len(triangles)),
        "textured":True
    }
    (root/"quality_report.json").write_text(json.dumps(quality,indent=2))
    (root/"model_metadata.json").write_text(json.dumps({
        "coordinate_system":"normalized_model_space",
        "normalization_scale":normalization,
        "source_center":center.tolist(),
        "source_extent":extent,
        "vertices":int(len(mesh.vertices)),
        "faces":int(len(mesh.faces)),
        "collision_triangles":int(len(triangles)),
        "textured":True,
        "texture_atlas":str(texture_file.name)
    },indent=2))
    output=root/"model.glb"
    if not output.exists() or output.stat().st_size<1024: raise PipelineError("GLB export failed.")
    progress("COMPLETE",100,"Textured reconstruction complete")
    return output
