"""One-use response keys. Only the public half is sent to GitHub."""
import os

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric.x25519 import X25519PrivateKey, X25519PublicKey
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.hkdf import HKDF


def generate():
    key = X25519PrivateKey.generate()
    return key.private_bytes(serialization.Encoding.Raw, serialization.PrivateFormat.Raw,
                             serialization.NoEncryption())


def public(private):
    return X25519PrivateKey.from_private_bytes(private).public_key().public_bytes(
        serialization.Encoding.Raw, serialization.PublicFormat.Raw)


def cipher(private, peer):
    shared = X25519PrivateKey.from_private_bytes(private).exchange(
        X25519PublicKey.from_public_bytes(peer))
    key = HKDF(hashes.SHA256(), 32, salt=None, info=b"dictate-project-v1").derive(shared)
    return AESGCM(key)


def prepare(recipient):
    # Reject unusable public keys before any operation can mutate the Project.
    private = generate()
    box = cipher(private, recipient)
    nonce = os.urandom(12)

    def seal(data, run_id):
        return public(private) + nonce + box.encrypt(nonce, data, run_id.encode("ascii"))
    return seal


def decrypt(private, data, run_id):
    return cipher(private, data[:32]).decrypt(data[32:44], data[44:], run_id.encode("ascii"))
