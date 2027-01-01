#!/usr/bin/env python3
"""Command-line client for the Liujin Remote local-network API.

Examples:
  set "LIUJIN_URL=http://192.168.1.100:18765"
  set "LIUJIN_TOKEN=PASTE_TOKEN_FROM_PHONE_HERE"
  python liujin_remote_client.py info
  python liujin_remote_client.py ls /storage/emulated/0/Download
  python liujin_remote_client.py get /storage/emulated/0/Download/a.txt a.txt
  python liujin_remote_client.py put a.txt /storage/emulated/0/Download/a.txt
  python liujin_remote_client.py shell "id; uname -a"
  python liujin_remote_client.py notify "Test" "Sent from the computer"

The service must be enabled on the phone, with the Allow remote commands and
data changes switch on for uploads, deletes, shell and notifications. The token
is shown in the phone's LAN remote settings; never commit a real token.
"""

import argparse
import http.client
import json
import os
import sys
import urllib.parse

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")


def parse_base_url(value):
    parsed = urllib.parse.urlsplit(value)
    if parsed.scheme != "http" or not parsed.hostname:
        raise SystemExit("--url must look like http://192.168.1.18:18765")
    return parsed.hostname, parsed.port or 80, parsed.path.rstrip("/")


def connection(host, port):
    return http.client.HTTPConnection(host, port, timeout=180)


def request(method, path, body=None, headers=None, url_args=None):
    host, port, base = url_args
    conn = connection(host, port)
    try:
        conn.request(method, base + path, body=body, headers=headers or {})
        response = conn.getresponse()
        data = response.read()
        return response.status, response.getheader("Content-Type", ""), data
    finally:
        conn.close()


def auth_headers(token, extra=None):
    headers = {"X-Liujin-Token": token}
    if extra:
        headers.update(extra)
    return headers


def api_json(method, path, token, body=None, query=None):
    if query:
        path += "?" + urllib.parse.urlencode(query)
    headers = auth_headers(token)
    payload = None
    if body is not None:
        payload = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
        headers["Content-Length"] = str(len(payload))
    status, _content_type, data = request(method, path, payload, headers, ARGS.url)
    try:
        result = json.loads(data.decode("utf-8"))
    except Exception:
        raise SystemExit("HTTP %s: %s" % (status, data[:500].decode("utf-8", "replace")))
    if status < 200 or status >= 300:
        error = result.get("error", "request failed") if isinstance(result, dict) else str(result)
        raise SystemExit("HTTP %s: %s" % (status, error))
    return result


def cmd_info(_args):
    print(json.dumps(api_json("GET", "/v1/info", ARGS.token), ensure_ascii=False, indent=2))


def cmd_ping(_args):
    print(json.dumps(api_json("GET", "/v1/ping", ARGS.token), ensure_ascii=False))


def cmd_ls(args):
    result = api_json("GET", "/v1/fs/list", ARGS.token, query={"path": args.path})
    print(json.dumps(result, ensure_ascii=False, indent=2))


def cmd_get(args):
    path = "/v1/file?" + urllib.parse.urlencode({"path": args.remote})
    host, port, base = ARGS.url
    conn = connection(host, port)
    try:
        conn.request("GET", base + path, headers=auth_headers(ARGS.token))
        response = conn.getresponse()
        if response.status != 200:
            data = response.read()
            try:
                message = json.loads(data.decode("utf-8")).get("error", "download failed")
            except Exception:
                message = data[:500].decode("utf-8", "replace")
            raise SystemExit("HTTP %s: %s" % (response.status, message))
        total = 0
        with open(args.local, "wb") as output:
            while True:
                chunk = response.read(65536)
                if not chunk:
                    break
                output.write(chunk)
                total += len(chunk)
        print("Saved %d bytes to %s" % (total, args.local))
    finally:
        conn.close()


def cmd_put(args):
    path = "/v1/file?" + urllib.parse.urlencode({"path": args.remote})
    host, port, base = ARGS.url
    size = os.path.getsize(args.local)
    conn = connection(host, port)
    try:
        conn.putrequest("PUT", base + path)
        conn.putheader("X-Liujin-Token", ARGS.token)
        conn.putheader("Content-Type", "application/octet-stream")
        conn.putheader("Content-Length", str(size))
        conn.endheaders()
        sent = 0
        with open(args.local, "rb") as source:
            while True:
                chunk = source.read(65536)
                if not chunk:
                    break
                conn.send(chunk)
                sent += len(chunk)
        response = conn.getresponse()
        data = response.read()
        try:
            result = json.loads(data.decode("utf-8"))
        except Exception:
            result = {"raw": data[:500].decode("utf-8", "replace")}
        if response.status < 200 or response.status >= 300:
            raise SystemExit("HTTP %s: %s" % (response.status, result.get("error", result)))
        print(json.dumps(result, ensure_ascii=False, indent=2))
    finally:
        conn.close()


def cmd_mkdir(args):
    print(json.dumps(api_json("POST", "/v1/fs/mkdir", ARGS.token,
                              query={"path": args.remote}), ensure_ascii=False, indent=2))


def cmd_rm(args):
    print(json.dumps(api_json("DELETE", "/v1/fs", ARGS.token,
                              query={"path": args.remote}), ensure_ascii=False, indent=2))


def cmd_shell(args):
    command = " ".join(args.shell_command)
    result = api_json("POST", "/v1/shell", ARGS.token, body={"command": command})
    print(json.dumps(result, ensure_ascii=False, indent=2))


def cmd_notify(args):
    result = api_json("POST", "/v1/notify", ARGS.token,
                      body={"title": args.title, "text": args.text})
    print(json.dumps(result, ensure_ascii=False))


def build_parser():
    parser = argparse.ArgumentParser(
        description="Liujin Remote LAN API client. Keep the token private.")
    parser.add_argument("--url", default=os.environ.get("LIUJIN_URL", ""),
                        help="Base URL shown in the phone dialog, e.g. http://192.168.1.18:18765")
    parser.add_argument("--token", default=os.environ.get("LIUJIN_TOKEN", ""),
                        help="Access token shown in the phone dialog (or set LIUJIN_TOKEN)")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("ping", help="Check the service and token").set_defaults(func=cmd_ping)
    sub.add_parser("info", help="Show device, version and capability information").set_defaults(func=cmd_info)

    ls = sub.add_parser("ls", help="List a shared-storage directory")
    ls.add_argument("path", nargs="?", default="")
    ls.set_defaults(func=cmd_ls)

    get = sub.add_parser("get", help="Download a shared-storage file")
    get.add_argument("remote")
    get.add_argument("local")
    get.set_defaults(func=cmd_get)

    put = sub.add_parser("put", help="Upload a file to shared storage (requires remote control)")
    put.add_argument("local")
    put.add_argument("remote")
    put.set_defaults(func=cmd_put)

    mk = sub.add_parser("mkdir", help="Create a shared-storage directory (requires remote control)")
    mk.add_argument("remote")
    mk.set_defaults(func=cmd_mkdir)

    rm = sub.add_parser("rm", help="Delete a file or empty directory (requires remote control)")
    rm.add_argument("remote")
    rm.set_defaults(func=cmd_rm)

    shell = sub.add_parser("shell", help="Run a command through Shizuku or Root (requires remote control)")
    shell.add_argument("shell_command", nargs=argparse.REMAINDER)
    shell.set_defaults(func=cmd_shell)

    notify = sub.add_parser("notify", help="Post a notification on the phone (requires remote control)")
    notify.add_argument("title")
    notify.add_argument("text")
    notify.set_defaults(func=cmd_notify)
    return parser


def main():
    parser = build_parser()
    args = parser.parse_args()
    if not args.url:
        parser.error("--url is required (or set LIUJIN_URL)")
    if not args.token:
        parser.error("--token is required (or set LIUJIN_TOKEN)")
    if not args.command:
        parser.error("a command is required")
    global ARGS
    ARGS = args
    ARGS.url = parse_base_url(args.url)
    args.func(args)


if __name__ == "__main__":
    main()
