#!/bin/bash
# Samiksha web app — macOS Local Launcher & Desktop App Installer
cd "$(dirname "$0")"
PORT=8765
URL="http://127.0.0.1:${PORT}/index.html"

echo "Starting Samiksha web app locally at ${URL}..."
echo "Keep this window open while using or installing the app. Press Ctrl+C to stop."

(sleep 1 && open "$URL") &

if command -v python3 >/dev/null 2>&1; then
  python3 -m http.server "$PORT" --bind 127.0.0.1
elif command -v python >/dev/null 2>&1; then
  python -m SimpleHTTPServer "$PORT"
else
  echo "Python was not found. Opening index.html directly in your browser..."
  open "./index.html"
fi
