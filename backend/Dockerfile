FROM colmap/colmap:latest
USER root
RUN apt-get update && apt-get install -y --no-install-recommends python3 python3-pip python3-venv libgomp1 libgl1 && rm -rf /var/lib/apt/lists/*
RUN python3 -m venv /opt/venv
ENV PATH="/opt/venv/bin:$PATH"
WORKDIR /srv
COPY requirements.txt requirements-reconstruction.txt ./
RUN pip install --no-cache-dir -r requirements-reconstruction.txt
COPY app ./app
ENV DATA_ROOT=/data
EXPOSE 8000
CMD ["uvicorn","app.main:app","--host","0.0.0.0","--port","8000","--proxy-headers","--forwarded-allow-ips=*"]
