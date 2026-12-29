#!/usr/bin/env python3
"""Builds the app for your own SparkChat server.

    sparkd key > network.json          (on the server)
    Tools/spark/configure_network.py network.json

Writes TMessagesProj/jni/tgnet/SparkNetwork.h and
TMessagesProj/src/main/java/org/telegram/messenger/SparkNetwork.java, and puts the
name and the address into the texts in res/values*/strings.xml.
"""
import ipaddress
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2] / "TMessagesProj"
HEADER = ROOT / "jni/tgnet/SparkNetwork.h"
JAVA = ROOT / "src/main/java/org/telegram/messenger/SparkNetwork.java"
TEXTS = ROOT / "src/main/res"


def quoted(s):
    return json.dumps(s, ensure_ascii=True)


def replace(text, pattern, value, what):
    text, n = re.subn(pattern, lambda m: m.group(1) + value + m.group(2), text, flags=re.M | re.S)
    if n != 1:
        sys.exit(f"cannot find where to put {what}")
    return text


def current(java, name):
    return re.search(r'String %s = "([^"]*)";' % name, java).group(1)


def rewrite_texts(old, new):
    """old and new: the app's name, domain and web address."""
    pairs = [(old[2] + "/", new[2] + "/"), (old[1], new[1]), (">%s<" % old[0], ">%s<" % new[0]), (old[0], new[0])]
    pairs = [(a, b) for a, b in pairs if a != b]
    for path in sorted(TEXTS.glob("values*/strings.xml")):
        before = text = path.read_text(encoding="utf-8")
        # In one pass, so that a new value is never taken for an old one. The names of the texts stay.
        if pairs:
            find = re.compile(r'name="[^"]*"|' + "|".join(re.escape(a) for a, _ in pairs))
            text = find.sub(lambda m: dict(pairs).get(m.group(0), m.group(0)), text)
        if text != before:
            path.write_text(text, encoding="utf-8")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    with open(sys.argv[1]) as f:
        c = json.load(f)
    ip = ipaddress.ip_address(c["ip"])
    port = int(c["port"])
    if not 0 < port < 65536:
        sys.exit("bad port")
    if not re.fullmatch(r"0x[0-9a-f]{16}", c["fingerprint"]):
        sys.exit("bad fingerprint")
    lines = c["public_key"].strip().splitlines()
    if lines[0] != "-----BEGIN RSA PUBLIC KEY-----" or lines[-1] != "-----END RSA PUBLIC KEY-----" or len(lines) < 4 \
            or not all(re.fullmatch(r"[A-Za-z0-9+/=]+", x) for x in lines[1:-1]):
        sys.exit("bad public key")
    if not re.fullmatch(r"https?://[A-Za-z0-9.\-:]+", c["web_url"]):
        sys.exit("bad web_url")
    if not re.fullmatch(r"[A-Za-z0-9.\-]+", c["domain"]):
        sys.exit("bad domain")
    if not re.fullmatch(r"\w[\w .\-]{0,29}", c["app_name"]):
        sys.exit("bad app_name: up to 30 letters, digits, spaces, dots and hyphens")

    h = HEADER.read_text()
    h = replace(h, r'^(#define SPARK_SERVER_IP )"[^"]*"($)', quoted(str(ip)), "the address")
    h = replace(h, r"^(#define SPARK_SERVER_IPV6 )\d($)", str(int(ip.version == 6)), "the address family")
    h = replace(h, r"^(#define SPARK_SERVER_PORT )\d+($)", str(port), "the port")
    h = replace(h, r"^(#define SPARK_SERVER_FINGERPRINT )\w+($)", c["fingerprint"] + "ULL", "the fingerprint")
    key = "\n".join('    "%s\\n" \\' % x for x in lines[:-1]) + '\n    "%s"' % lines[-1]
    h = replace(h, r"^(#define SPARK_SERVER_KEY \\\n).*?(\n\n#endif)", key, "the key")
    HEADER.write_text(h)

    j = JAVA.read_text()
    names = ("APP_NAME", "DOMAIN", "WEB_URL")
    new = (c["app_name"], c["domain"], c["web_url"])
    rewrite_texts([current(j, name) for name in names], new)
    for name, value in zip(names, new):
        j = replace(j, r"(String %s = )\"[^\"]*\"(;)" % name, quoted(value), name)
    JAVA.write_text(j)
    print(f"The app will use {ip} port {port}, and call itself a client of {c['domain']}.")


if __name__ == "__main__":
    main()
