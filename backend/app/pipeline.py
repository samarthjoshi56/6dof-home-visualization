import subprocess
from pathlib import Path

class PipelineError(RuntimeError):
    pass

def run(args: list[str]) -> None:
    result = subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if result.returncode:
        raise PipelineError("Command failed: " + " ".join(args) + "\n" + result.stdout[-10000:])

def reconstruct(root: Path, progress) -> Path:
    images = root / "input" / "images"
    frames = [p for p in images.iterdir() if p.suffix.lower() in {".jpg", ".jpeg", ".png"}]
    if len(frames) < 12:
        raise PipelineError("At least 12 images are required.")
    database, sparse, dense = root / "database.db", root / "sparse", root / "dense"
    sparse.mkdir(exist_ok=True)
    progress("FEATURES", 10, "Extracting visual features")
    run(["colmap", "feature_extractor", "--database_path", str(database), "--image_path", str(images),
         "--ImageReader.single_camera", "1", "--SiftExtraction.use_gpu", "0"])
    progress("MATCHING", 25, "Matching overlapping images")
    run(["colmap", "exhaustive_matcher", "--database_path", str(database), "--SiftMatching.use_gpu", "0"])
    progress("POSES", 45, "Estimating camera poses and sparse geometry")
    run(["colmap", "mapper", "--database_path", str(database), "--image_path", str(images), "--output_path", str(sparse)])
    models = [p for p in sparse.iterdir() if p.is_dir()]
    if not models:
        raise PipelineError("No images registered. Capture more overlap and avoid blank or reflective walls.")
    progress("DENSE", 60, "Building dense reconstruction")
    run(["colmap", "image_undistorter", "--image_path", str(images), "--input_path", str(models[0]),
         "--output_path", str(dense), "--output_type", "COLMAP"])
    run(["colmap", "patch_match_stereo", "--workspace_path", str(dense), "--workspace_format", "COLMAP",
         "--PatchMatchStereo.geom_consistency", "true"])
    run(["colmap", "stereo_fusion", "--workspace_path", str(dense), "--workspace_format", "COLMAP",
         "--input_type", "geometric", "--output_path", str(dense / "fused.ply")])
    progress("MESH", 80, "Generating mobile GLB mesh")
    try:
        import open3d as o3d
        import trimesh
    except ImportError as exc:
        raise PipelineError("Install extras with: pip install -r requirements-reconstruction.txt") from exc
    cloud = o3d.io.read_point_cloud(str(dense / "fused.ply"))
    cloud.estimate_normals()
    mesh, _ = o3d.geometry.TriangleMesh.create_from_point_cloud_poisson(cloud, depth=9)
    # Transfer observed point colours to reconstructed vertices. This creates a coloured
    # surface; it is not a UV texture atlas and does not recover hidden surfaces.
    if cloud.has_colors() and len(mesh.vertices):
        tree = o3d.geometry.KDTreeFlann(cloud)
        vertex_colors = []
        for vertex in mesh.vertices:
            _, indices, _ = tree.search_knn_vector_3d(vertex, 1)
            vertex_colors.append(cloud.colors[indices[0]])
        mesh.vertex_colors = o3d.utility.Vector3dVector(vertex_colors)
    mesh.remove_degenerate_triangles()
    mesh.remove_duplicated_triangles()
    mesh.remove_duplicated_vertices()
    ply = root / "mesh.ply"
    o3d.io.write_triangle_mesh(str(ply), mesh)
    scene = trimesh.load(str(ply), force="scene")
    output = root / "model.glb"
    scene.export(str(output), file_type="glb")
    if not output.exists() or output.stat().st_size < 1024:
        raise PipelineError("GLB export failed.")
    progress("COMPLETE", 100, "Reconstruction complete")
    return output
