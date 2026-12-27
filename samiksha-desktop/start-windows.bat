@echo off
title Samiksha web app
cd /d "%~dp0"
set PORT=8765
set URL=http://127.0.0.1:%PORT%/index.html

echo Starting Samiksha web app locally at %URL%...
echo Keep this window open while using or installing the app. Press Ctrl+C to stop.

where python >nul 2>nul
if %errorlevel%==0 (
  start "" "%URL%"
  python -m http.server %PORT% --bind 127.0.0.1
  goto :eof
)

where py >nul 2>nul
if %errorlevel%==0 (
  start "" "%URL%"
  py -3 -m http.server %PORT% --bind 127.0.0.1
  goto :eof
)

REM Fallback: built-in Windows PowerShell local web server (zero dependencies)
start "" "%URL%"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$listener = New-Object System.Net.HttpListener; $listener.Prefixes.Add('http://127.0.0.1:%PORT%/'); $listener.Start();" ^
  "$root = (Get-Location).Path;" ^
  "$types = @{'.html'='text/html; charset=utf-8';'.js'='application/javascript; charset=utf-8';'.svg'='image/svg+xml';'.webmanifest'='application/manifest+json; charset=utf-8';'.json'='application/json; charset=utf-8'};" ^
  "while ($listener.IsListening) { $ctx = $listener.GetContext(); $rel = $ctx.Request.Url.AbsolutePath.TrimStart('/'); if ([string]::IsNullOrEmpty($rel)) { $rel = 'index.html' }; $file = Join-Path $root $rel; if (Test-Path $file -PathType Leaf) { $ext = [System.IO.Path]::GetExtension($file).ToLower(); $ctx.Response.ContentType = if ($types.ContainsKey($ext)) { $types[$ext] } else { 'application/octet-stream' }; $bytes = [System.IO.File]::ReadAllBytes($file); $ctx.Response.OutputStream.Write($bytes, 0, $bytes.Length); } else { $ctx.Response.StatusCode = 404 }; $ctx.Response.Close(); }"
