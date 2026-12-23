"""Run with `python app.py`, then open http://127.0.0.1:5000"""
from flask import Flask, jsonify, render_template

from news import Collector

app = Flask(__name__)
collector = Collector()


@app.get("/")
def index():
    return render_template("index.html")


@app.get("/api/news")
def api_news():
    response = jsonify(collector.snapshot())
    response.headers["Cache-Control"] = "no-store"
    return response


if __name__ == "__main__":
    collector.start()
    app.run(port=5000)
