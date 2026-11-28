import urllib.request
import json

url = 'https://tmpfiles.org/api/v1/upload'
filepath = 'app/build/outputs/apk/debug/app-debug.apk'
filename = 'app-debug.apk'

boundary = '----WebKitFormBoundary7MA4YWxkTrZu0gW'
body = bytearray()
body.extend(f'--{boundary}\r\n'.encode('utf-8'))
body.extend(f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'.encode('utf-8'))
body.extend(f'Content-Type: application/vnd.android.package-archive\r\n\r\n'.encode('utf-8'))

print("Reading APK file...")
with open(filepath, 'rb') as f:
    body.extend(f.read())

body.extend(f'\r\n--{boundary}--\r\n'.encode('utf-8'))

req = urllib.request.Request(url, data=body, method='POST')
req.add_header('Content-Type', f'multipart/form-data; boundary={boundary}')

print("Uploading to tmpfiles.org...")
try:
    with urllib.request.urlopen(req, timeout=180) as response:
        res_data = response.read().decode('utf-8')
        print("SUCCESS_RESPONSE:", res_data)
        res_json = json.loads(res_data)
        data_url = res_json.get('data', {}).get('url', '')
        if data_url:
            # Convert https://tmpfiles.org/xyz to https://tmpfiles.org/dl/xyz for direct download
            dl_url = data_url.replace("tmpfiles.org/", "tmpfiles.org/dl/")
            print("DIRECT_DOWNLOAD_URL:", dl_url)
except Exception as e:
    print("ERROR:", e)
