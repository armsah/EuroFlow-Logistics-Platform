FROM python@sha256:b47659d21a60135f52f162f9a9234784dcef99bdbaf6cd57c8486bfd0eddb29d

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

RUN python -m pip uninstall -y msgpack setuptools urllib3 wheel \
    && python -m pip uninstall -y pip \
    && rm -rf /root/.cache /usr/local/lib/python3.13/ensurepip

WORKDIR /app

COPY --chown=10001:10001 receiver.py /app/receiver.py

RUN mkdir -p /data \
    && chown 10001:10001 /data

USER 10001:10001

CMD ["python", "/app/receiver.py"]
