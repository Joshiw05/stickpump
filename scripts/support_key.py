#!/usr/bin/env python3
"""Mitwirkenden-Schlüssel für "Entwickler unterstützen" (ECDSA P-256, nur openssl und Python nötig).

  support_key.py init  ORDNER            erzeugt ORDNER/support-private.pem (Ordner MUSS außerhalb des Repos liegen)
                                         und gibt den öffentlichen Schlüssel für SupportConfig.CONTRIBUTOR_PUBLIC_KEY aus
  support_key.py issue ORDNER NAME       gibt einen Schlüssel für NAME aus (z. B. den Namen der mitwirkenden Person)
  support_key.py public ORDNER           gibt den öffentlichen Schlüssel noch einmal aus

Der private Schlüssel gehört nie ins Repo und nie in einen Chat. Format: SP1.<Name>.<Signatur>, beide base64url.
"""
import base64, os, subprocess, sys, tempfile

def b64(b): return base64.urlsafe_b64encode(b).rstrip(b"=").decode()

def run(*args, data=None):
    return subprocess.run(args, input=data, capture_output=True, check=True).stdout

def private_path(folder): return os.path.join(folder, "support-private.pem")

def public_point(folder):
    spki = run("openssl", "ec", "-in", private_path(folder), "-pubout", "-outform", "DER")
    return spki[-65:]

def der_to_raw(der):
    assert der[0] == 0x30
    i = 2 if der[1] < 0x80 else 2 + (der[1] & 0x7F)
    out = b""
    for _ in range(2):
        assert der[i] == 0x02
        n = der[i + 1]
        v = der[i + 2:i + 2 + n]
        out += v.lstrip(b"\0").rjust(32, b"\0")
        i += 2 + n
    return out

def main():
    if len(sys.argv) < 3: sys.exit(__doc__)
    cmd, folder = sys.argv[1], os.path.abspath(sys.argv[2])
    if cmd == "init":
        repo = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip()
        if repo and os.path.commonpath([repo, folder]) == repo: sys.exit("Ordner liegt im Repo, bitte einen anderen wählen.")
        os.makedirs(folder, exist_ok=True)
        if os.path.exists(private_path(folder)): sys.exit("Es gibt dort schon einen Schlüssel, nichts überschrieben.")
        run("openssl", "ecparam", "-name", "prime256v1", "-genkey", "-noout", "-out", private_path(folder))
        os.chmod(private_path(folder), 0o600)
        print("Öffentlicher Schlüssel (in SupportConfig.CONTRIBUTOR_PUBLIC_KEY eintragen):\n" + b64(public_point(folder)))
    elif cmd == "public":
        print(b64(public_point(folder)))
    elif cmd == "issue" and len(sys.argv) == 4:
        name = sys.argv[3].encode()
        if not 0 < len(name) <= 64: sys.exit("Name: 1 bis 64 Bytes.")
        with tempfile.NamedTemporaryFile() as f:
            f.write(name); f.flush()
            der = run("openssl", "dgst", "-sha256", "-sign", private_path(folder), f.name)
        print(f"SP1.{b64(name)}.{b64(der_to_raw(der))}")
    else:
        sys.exit(__doc__)

main()
