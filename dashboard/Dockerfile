FROM python:3.13-slim
RUN useradd -r -u 10001 dash
WORKDIR /app
COPY server.py ./
COPY static ./static
USER dash
EXPOSE 8080
CMD ["python3", "-I", "server.py"]
