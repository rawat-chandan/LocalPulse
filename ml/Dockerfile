FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY localpulse_ml ./localpulse_ml
RUN adduser --disabled-password --gecos "" app && mkdir /model && chown app /model
USER app
ENV MODEL_DIR=/model
# The first model learns from made-up data, so there is something to serve before real data exists.
RUN python -m localpulse_ml.training
EXPOSE 8000
CMD ["sh", "-c", "exec uvicorn localpulse_ml.service:app --host 0.0.0.0 --port ${PORT:-8000}"]
