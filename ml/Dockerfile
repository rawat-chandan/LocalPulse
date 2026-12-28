FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY localpulse_ml ./localpulse_ml
RUN adduser --disabled-password --gecos "" app && mkdir /model && chown app /model
USER app
# One thread is enough here. A small share of a big machine is slower with one thread per core.
ENV MODEL_DIR=/model OMP_NUM_THREADS=1
EXPOSE 8000
CMD ["sh", "-c", "exec uvicorn localpulse_ml.service:app --host 0.0.0.0 --port ${PORT:-8000}"]
