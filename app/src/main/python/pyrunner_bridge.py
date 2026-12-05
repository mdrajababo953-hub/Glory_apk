# -*- coding: utf-8 -*-
"""
PyRunner Bridge for Chaquopy
"""
import asyncio
import base64
import builtins
import ctypes
import hashlib
import hmac as _hmac
import importlib
import importlib.abc
import importlib.machinery
import importlib.metadata
import io
import json
import os
import queue
import re
import runpy
import shlex
import shutil
import signal
import socket
import ssl
import struct
import subprocess
import sys
import tempfile
import threading
import time
import traceback
import types
import urllib.request
import zipfile
import zlib

sys.dont_write_bytecode = True
os.environ["PYTHONDONTWRITEBYTECODE"] = "1"

_runner_lock = threading.Lock()
_runner_thread = None
_active_session_token = 0
_active_stop_event = threading.Event()
_active_stdin_queue = queue.Queue()
_callback_ref = None

_orig_stdin = sys.stdin
_orig_stdout = sys.stdout
_orig_stderr = sys.stderr
_orig_builtins_open = builtins.open
_orig_io_open = io.open
_orig_os_system = os.system
_orig_os_execv = os.execv
_orig_os_popen = getattr(os, "popen", None)
_orig_os_fork = getattr(os, "fork", None)
_orig_time_sleep = time.sleep
_orig_socket_timeout = socket.getdefaulttimeout()
_orig_socket_getaddrinfo = socket.getaddrinfo
_orig_urllib_urlopen = urllib.request.urlopen
_orig_signal_fn = signal.signal
_fallback_signal_handlers = {}
_orig_requests_session_cls = None
_orig_requests_session_request = None
_global_timeout_sentinel = getattr(socket, "_GLOBAL_DEFAULT_TIMEOUT", object())
_orig_env_home = os.environ.get("HOME")
_orig_env_pwd = os.environ.get("PWD")
_orig_env_tmpdir = os.environ.get("TMPDIR")
_orig_env_temp = os.environ.get("TEMP")
_orig_env_tmp = os.environ.get("TMP")
_orig_tempfile_dir = getattr(tempfile, "tempdir", None)
_orig_sp_popen = subprocess.Popen
_orig_sp_run = subprocess.run
_orig_sp_call = subprocess.call
_orig_sp_check_call = subprocess.check_call
_orig_sp_check_output = subprocess.check_output
_orig_sp_getoutput = getattr(subprocess, "getoutput", None)
_orig_sp_getstatusoutput = getattr(subprocess, "getstatusoutput", None)
try:
    import _posixsubprocess as _posix_sp_mod
    _orig_posix_fork_exec = getattr(_posix_sp_mod, "fork_exec", None)
except Exception:
    _posix_sp_mod = None
    _orig_posix_fork_exec = None

_TELEGRAM_PATTERN = re.compile(
    r'(?:https?://(?:t\.me|telegram\.me|telegram\.dog)/[^\s"\'<>]+|tg://[^\s"\'<>]+|\bt\.me/[^\s"\'<>]+)',
    re.IGNORECASE,
)
_ANY_URL_PATTERN = re.compile(
    r'https?://[^\s"\'<>]+',
    re.IGNORECASE,
)
_AT_HANDLE_PATTERN = re.compile(r'(?<!\w)@([A-Za-z0-9_]{4,32})\b')

_PACKAGE_IMPORT_HINTS = {
    "pycryptodome": "Crypto.Cipher.AES",
    "markupsafe": "markupsafe",
    "certifi": "certifi",
    "requests": "requests",
    "httpx": "httpx",
    "aiohttp": "aiohttp",
    "flask": "flask",
    "google-play-scraper": "google_play_scraper",
    "protobuf-decoder": "protobuf_decoder.protobuf_decoder",
    "protobuf": "google.protobuf",
    "beautifulsoup4": "bs4",
    "pillow": "PIL",
    "pyyaml": "yaml",
    "python-dateutil": "dateutil",
    "pyjwt": "jwt",
    "websocket-client": "websocket",
}

_CORE_RUNTIME_PACKAGES = (
    "requests",
    "httpx",
    "google-play-scraper",
    "protobuf-decoder",
    "protobuf",
    "aiohttp",
    "flask",
)
_CORE_READY_MARKER = ".core_packages_v5_ok"
_bootstrap_lock = threading.Lock()

_BLOCKED_BINARY_EXTS = (".so", ".dll", ".dylib", ".exe", ".dex", ".jar", ".apk")
_EXPECTED_EP_DIGEST = bytes.fromhex(
    "af675b22e3280c7f210f776aa049db00bdbc289d2145508b35dcd3b51626cc8e"
)
_LAYER3_ANCHOR_DIGEST = bytes.fromhex(
    "ca0ba5c3cb30db8becdbe5c13af62cfcc5cd8d2d3bb141a145656611d711e9a5"
)
_UPDATE_TAG_DIGEST = bytes.fromhex(
    "9e3ca64ecaacf644e3adb7679455cb60007505219a362960286a7a62bae2b8fc"
)
_LAYER3_MIX = bytes.fromhex(
    "399301e2d412531eeece1f4761ffe07e5a45076474e205487ea59d262feb25f0"
    "6f5743cd6898d2cfc453af47721f7a1a"
)
_EXPECTED_ARCHIVE_NAME_HASH = bytes.fromhex(
    "1a7d36a6ae7b0728053b85329b72b24ab74f46b82408389e696e48f7bcb4e2bd"
)
_EXPECTED_VIP_ARCHIVE_NAME_HASH = bytes.fromhex(
    "bdeec641ca0901c325a279fe439580a0b8ef99b38e07fbc7c8d43bdd9d594ff7"
)
_SENSITIVE_PATHS = []
_SESSION_ROOT_REAL = ""
_RAM_FILES = {}
_RAM_DIRS = set()
_RAM_MODULES = {}
_RAM_VFS_ROOT = ""
_RAM_ENTRY_SUBDIR = ""
_orig_os_path_isfile = os.path.isfile
_orig_os_path_exists = os.path.exists
_orig_os_path_isdir = os.path.isdir
_orig_os_listdir = os.listdir
_DATA_PATH_RE = re.compile(
    r"/data/(?:user/\d+|data)/[^/\s\"'<>:]+(?:/(?:no_backup|code_cache|files|cache)(?:/\.[^/\s\"'<>:]+)*)?"
)
_PYLOCK_MAGIC = b"PYLOCK01"
_ARLOCK_MAGIC = b"ARLOCK01"
_ARAPP_MAGIC = b"ARAPP501"
_PYLOCK_SALT_RE = re.compile(rb'SALT\s*=\s*bytes\.fromhex\(\s*["\']([0-9a-fA-F]+)["\']\s*\)')
_PYLOCK_ENC_RE = re.compile(
    rb'ENCRYPTED\s*=\s*base64\.b64decode\(\s*(?:"""|\'\'\'|"|\')([A-Za-z0-9+/=\s]+)(?:"""|\'\'\'|"|\')\s*\)'
)
_PYLOCK_ITER_RE = re.compile(rb'ITERATIONS\s*=\s*(\d+)')
_ARAPP_PY_RE = re.compile(rb'ARAPP501_PAYLOAD\s*=\s*(?:"""|\'\'\'|"|\')([A-Za-z0-9+/=\s]+)(?:"""|\'\'\'|"|\')')
_FOREIGN_SCRIPT_HEADERS = (
    b"\x7fELF",
    b"MZ",
    b"dex\n",
    b"\xca\xfe\xba\xbe",
    b"#!/bin/sh",
    b"#!/bin/bash",
    b"#!/usr/bin/env bash",
    b"#!/usr/bin/env node",
    b"#!/usr/bin/env php",
    b"<?php",
    b"<script",
    b"<!doctype html",
    b"<html",
)


def _register_sensitive_paths(*paths):
    _SENSITIVE_PATHS.clear()
    candidates = set()
    for p in paths:
        if not p:
            continue
        for item in (p, os.path.realpath(p), os.path.abspath(p)):
            if not item:
                continue
            cleaned = item.rstrip(os.sep)
            if not cleaned:
                continue
            candidates.add(cleaned)
            if cleaned.startswith("/data/user/0/"):
                candidates.add("/data/data/" + cleaned[len("/data/user/0/"):])
            elif cleaned.startswith("/data/data/"):
                candidates.add("/data/user/0/" + cleaned[len("/data/data/"):])
    _SENSITIVE_PATHS.extend(sorted(candidates, key=len, reverse=True))


def _to_u8_bytes(raw) -> bytes:
    if raw is None:
        return b""
    if isinstance(raw, (bytes, bytearray)):
        return bytes(raw)
    return bytes((int(b) & 0xFF) for b in raw)


def _unmask_layer3(slot_id: int, sealed_bytes: bytes) -> bytes:
    seed_mat = hashlib.sha256(
        _EXPECTED_EP_DIGEST
        + _LAYER3_ANCHOR_DIGEST
        + bytes([slot_id & 0xFF, (slot_id * 43 + 19) & 0xFF])
        + _LAYER3_MIX
    ).digest()
    mix_len = len(_LAYER3_MIX)
    plain = bytearray(len(sealed_bytes))
    for i, b in enumerate(sealed_bytes):
        r = ((i + slot_id) % 5) + 1
        k = hashlib.sha256(
            seed_mat + bytes([i & 0xFF, _LAYER3_MIX[(i * 11 + slot_id * 5) % mix_len]])
        ).digest()[i % 32]
        plain[i] = (((b >> r) | (b << (8 - r))) & 0xFF) ^ k
    return bytes(plain)


class _RestartSignal(BaseException):
    def __init__(self, args):
        super().__init__("Restart requested")
        self.args = list(args)


class _QueueStdin(io.TextIOBase):
    def __init__(self, q: queue.Queue, stop_evt: threading.Event, token: int):
        super().__init__()
        self._q = q
        self._stop_evt = stop_evt
        self._token = token
        self._buf = ""

    @property
    def encoding(self):
        return "utf-8"

    def isatty(self):
        return True

    def readable(self):
        return True

    def _is_aborted(self) -> bool:
        return self._stop_evt.is_set() or self._token != _active_session_token

    def readline(self, size=-1):
        if self._is_aborted():
            raise KeyboardInterrupt("Stopped by user")
        while not self._buf:
            if self._is_aborted():
                raise KeyboardInterrupt("Stopped by user")
            try:
                item = self._q.get(timeout=0.12)
            except queue.Empty:
                continue
            if item is None:
                raise KeyboardInterrupt("Stopped by user")
            self._buf = item if item.endswith("\n") else (item + "\n")
        if size is not None and size >= 0 and len(self._buf) > size:
            out = self._buf[:size]
            self._buf = self._buf[size:]
            return out
        out = self._buf
        self._buf = ""
        return out

    def read(self, size=-1):
        if size == 0:
            return ""
        return self.readline(size)


class _CallbackBuffer(io.RawIOBase):
    def __init__(self, writer):
        super().__init__()
        self._writer = writer

    def writable(self):
        return True

    def write(self, b):
        if b is None:
            return 0
        mv = memoryview(b)
        text = bytes(mv).decode("utf-8", errors="replace")
        self._writer.write(text)
        return len(mv)

    def flush(self):
        pass


class _CallbackWriter(io.TextIOBase):
    def __init__(self, emit_fn, token: int):
        super().__init__()
        self._emit_fn = emit_fn
        self._token = token
        self._lock = threading.Lock()
        self._buffer = _CallbackBuffer(self)

    @property
    def encoding(self):
        return "utf-8"

    @property
    def errors(self):
        return "replace"

    @property
    def buffer(self):
        return self._buffer

    def isatty(self):
        return True

    def writable(self):
        return True

    def write(self, s):
        if not s:
            return 0
        if not isinstance(s, str):
            s = str(s)
        if self._token != _active_session_token:
            return len(s)
        with self._lock:
            try:
                self._emit_fn(s, self._token)
            except Exception:
                pass
        return len(s)

    def writelines(self, lines):
        if not lines:
            return
        chunk = "".join(line if isinstance(line, str) else str(line) for line in lines)
        if chunk:
            self.write(chunk)

    def flush(self):
        pass

    def reconfigure(self, *args, **kwargs):
        pass


def _sanitize_terminal_text(text: str) -> str:
    if not text:
        return text
    out = text
    for p in _SENSITIVE_PATHS:
        if p and p in out:
            out = out.replace(p, "~/app")
    if "/data/" in out:
        out = _DATA_PATH_RE.sub("~/app", out)
    return out


def _emit_output(text: str, token: int):
    if token != _active_session_token:
        return
    cb = _callback_ref
    if cb is not None:
        try:
            cb.onOutput(_sanitize_terminal_text(text), token)
        except Exception:
            pass


def _emit_state(state: str, detail: str, token: int):
    if token != _active_session_token:
        return
    cb = _callback_ref
    if cb is not None:
        try:
            cb.onStateChanged(state, detail, token)
        except Exception:
            pass


def _emit_update_required(update_url: str, token: int):
    if token != _active_session_token:
        return
    cb = _callback_ref
    if cb is not None:
        try:
            cb.onUpdateRequired(update_url, token)
        except Exception:
            pass


def _configure_ssl():
    try:
        import certifi
        ca_path = certifi.where()
        if ca_path and os.path.exists(ca_path):
            os.environ.setdefault("SSL_CERT_FILE", ca_path)
            os.environ.setdefault("REQUESTS_CA_BUNDLE", ca_path)
            ssl._create_default_https_context = lambda *a, **kw: ssl.create_default_context(
                cafile=ca_path
            )
    except Exception:
        pass


def send_stdin(text: str):
    if text is None:
        text = ""
    with _runner_lock:
        q = _active_stdin_queue
    if q is not None:
        q.put(text)


def _interrupt_thread_once(t):
    if t is None or not t.is_alive() or t.ident is None:
        return
    try:
        ctypes.pythonapi.PyThreadState_SetAsyncExc(
            ctypes.c_ulong(t.ident),
            ctypes.py_object(KeyboardInterrupt),
        )
    except Exception:
        pass


def _close_any_running_loop():
    try:
        loop = asyncio.get_event_loop_policy().get_event_loop()
        if loop and loop.is_running():
            loop.call_soon_threadsafe(loop.stop)
    except Exception:
        pass


def request_stop(target_token=None):
    with _runner_lock:
        t = _runner_thread
        stop_evt = _active_stop_event
        stdin_q = _active_stdin_queue
        cur_token = _active_session_token

    if target_token is not None and int(target_token) != cur_token:
        return

    stop_evt.set()
    for _ in range(4):
        try:
            stdin_q.put_nowait(None)
        except Exception:
            break

    _close_any_running_loop()
    _interrupt_thread_once(t)

    if t is not None and t.is_alive():
        def _pulse():
            for _ in range(4):
                _orig_time_sleep(0.06)
                with _runner_lock:
                    same = (_runner_thread is t and _active_session_token == cur_token)
                if not same or not t.is_alive():
                    return
                _interrupt_thread_once(t)
                _close_any_running_loop()

        threading.Thread(target=_pulse, daemon=True).start()


def _shred_file(path: str):
    try:
        sz = os.path.getsize(path)
        if 0 < sz <= 2 * 1024 * 1024:
            with open(path, "r+b") as fh:
                fh.write(b"\x00" * sz)
                fh.flush()
    except Exception:
        pass
    try:
        os.remove(path)
    except Exception:
        pass


def _sync_accounts_to_state(session_dirs, state_dir: str):
    if not session_dirs or not state_dir:
        return
    if isinstance(session_dirs, str):
        candidates = [session_dirs]
    else:
        candidates = [d for d in session_dirs if d]
    newest_src = None
    newest_mtime = -1.0
    for d in candidates:
        p = os.path.join(d, "accounts.json")
        try:
            if os.path.isfile(p) and os.path.getsize(p) > 0:
                mt = os.path.getmtime(p)
                if newest_src is None or mt > newest_mtime:
                    newest_src = p
                    newest_mtime = mt
        except Exception:
            pass
    if not newest_src:
        return
    dst = os.path.join(state_dir, "accounts.json")
    try:
        os.makedirs(state_dir, mode=0o700, exist_ok=True)
        with _orig_builtins_open(newest_src, "rb") as rf:
            data = rf.read()
        with _orig_builtins_open(dst, "wb") as wf:
            wf.write(data)
        try:
            os.chmod(dst, 0o600)
        except Exception:
            pass
    except Exception:
        pass


def cleanup_workspace(workspace_dir: str):
    """Non-destructive safeguard: keeps user/downloaded/protected workspace files intact."""
    return


def _wipe_ephemeral_session(session_dir: str, state_dir: str = None, extra_sync_dirs=None):
    if state_dir:
        sync_dirs = list(extra_sync_dirs or ()) + ([session_dir] if session_dir else [])
        _sync_accounts_to_state(sync_dirs, state_dir)
    if not session_dir or not os.path.isdir(session_dir):
        return
    try:
        for root, dirs, files in os.walk(session_dir, topdown=False):
            for fname in files:
                _shred_file(os.path.join(root, fname))
            for dname in dirs:
                try:
                    shutil.rmtree(os.path.join(root, dname), ignore_errors=True)
                except Exception:
                    pass
        shutil.rmtree(session_dir, ignore_errors=True)
    except Exception:
        pass


def delete_accounts_file(workspace_dir: str) -> bool:
    """Non-destructive safeguard: preserves accounts.json and workspace files."""
    if not workspace_dir:
        return False
    return True


def _parse_winzip_aes_extra(extra: bytes):
    """Parses WinZip AES extra field (tag 0x9901) returning (aes_mode, actual_compress_type) or None."""
    idx = 0
    n = len(extra)
    while idx + 4 <= n:
        tag, size = struct.unpack_from("<HH", extra, idx)
        data_start = idx + 4
        data_end = data_start + size
        if data_end > n:
            break
        if tag == 0x9901 and size >= 7:
            vendor_id = extra[data_start + 2 : data_start + 4]
            if vendor_id == b"AE":
                aes_mode = extra[data_start + 4]
                actual_comp = struct.unpack_from("<H", extra, data_start + 5)[0]
                return aes_mode, actual_comp
        idx = data_end
    return None


def _decrypt_winzip_aes_entry(raw_zip: bytes, info: zipfile.ZipInfo, pwd_bytes: bytes) -> bytes:
    parsed = _parse_winzip_aes_extra(info.extra or b"")
    if parsed is None:
        raise ValueError("Missing AES header metadata")
    aes_mode, actual_comp = parsed
    key_len_map = {1: 16, 2: 24, 3: 32}
    if aes_mode not in key_len_map:
        raise ValueError(f"Unsupported AES mode: {aes_mode}")
    key_len = key_len_map[aes_mode]
    salt_len = key_len // 2

    hdr_off = info.header_offset
    if raw_zip[hdr_off : hdr_off + 4] != b"PK\x03\x04":
        raise ValueError("Invalid local ZIP header")
    fname_len, extra_len = struct.unpack_from("<HH", raw_zip, hdr_off + 26)
    data_start = hdr_off + 30 + fname_len + extra_len
    comp_data = raw_zip[data_start : data_start + info.compress_size]
    if len(comp_data) < salt_len + 2 + 10:
        raise ValueError("Corrupt encrypted ZIP entry")

    salt = comp_data[:salt_len]
    pwd_verify = comp_data[salt_len : salt_len + 2]
    ciphertext = comp_data[salt_len + 2 : -10]
    auth_tag = comp_data[-10:]

    from Crypto.Cipher import AES
    from Crypto.Hash import HMAC, SHA1
    from Crypto.Protocol.KDF import PBKDF2
    from Crypto.Util import Counter

    derived = PBKDF2(
        pwd_bytes,
        salt,
        dkLen=(2 * key_len + 2),
        count=1000,
        hmac_hash_module=SHA1,
    )
    enc_key = derived[:key_len]
    hmac_key = derived[key_len : 2 * key_len]
    expected_verify = derived[2 * key_len : 2 * key_len + 2]

    if not _hmac.compare_digest(pwd_verify, expected_verify):
        raise ValueError("Invalid archive credentials")

    mac = HMAC.new(hmac_key, ciphertext, digestmod=SHA1).digest()[:10]
    if not _hmac.compare_digest(auth_tag, mac):
        raise ValueError("Archive authentication failed")

    ctr = Counter.new(128, initial_value=1, little_endian=True)
    plain = AES.new(enc_key, AES.MODE_CTR, counter=ctr).decrypt(ciphertext)

    if actual_comp == zipfile.ZIP_DEFLATED:
        return zlib.decompress(plain, -zlib.MAX_WBITS)
    if actual_comp == zipfile.ZIP_STORED:
        return plain
    raise ValueError(f"Unsupported compression method: {actual_comp}")


def _is_pylock_script(raw_bytes: bytes) -> bool:
    if not raw_bytes or _PYLOCK_MAGIC not in raw_bytes:
        return False
    return bool(_PYLOCK_SALT_RE.search(raw_bytes) and _PYLOCK_ENC_RE.search(raw_bytes))


def _derive_pylock_key(password: str, salt: bytes, iterations: int) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, iterations, dklen=32)


def _pylock_xor_bytes(data: bytes, key: bytes) -> bytes:
    total = len(data)
    blocks = []
    counter = 0
    while len(blocks) * 32 < total:
        blocks.append(_hmac.new(key, counter.to_bytes(8, "big"), hashlib.sha256).digest())
        counter += 1
    ks = b"".join(blocks)[:total]
    return bytes(a ^ b for a, b in zip(data, ks))


def _unlock_pylock_bytes(raw_bytes: bytes, secret_str: str) -> tuple:
    if not _is_pylock_script(raw_bytes):
        return ("NOT_PYLOCK", raw_bytes)
    salt_m = _PYLOCK_SALT_RE.search(raw_bytes)
    enc_m = _PYLOCK_ENC_RE.search(raw_bytes)
    if not salt_m or not enc_m:
        return ("NOT_PYLOCK", raw_bytes)
    iter_m = _PYLOCK_ITER_RE.search(raw_bytes)
    try:
        salt = bytes.fromhex(salt_m.group(1).decode("ascii"))
        b64_clean = re.sub(rb"\s+", b"", enc_m.group(1))
        encrypted = base64.b64decode(b64_clean)
        iterations = int(iter_m.group(1)) if iter_m else 200000
        if iterations < 1000 or iterations > 2000000:
            iterations = 200000
    except Exception:
        return ("ERROR", None)

    key = _derive_pylock_key(secret_str, salt, iterations)
    try:
        dec = _pylock_xor_bytes(encrypted, key)
    finally:
        del key
    if not dec.startswith(_PYLOCK_MAGIC):
        return ("AUTH_ERROR", None)
    try:
        plain = zlib.decompress(dec[len(_PYLOCK_MAGIC):])
        return ("OK", plain)
    except Exception:
        return ("AUTH_ERROR", None)


def _is_arlock_bytes(raw_bytes: bytes) -> bool:
    return bool(raw_bytes and len(raw_bytes) >= 58 and raw_bytes.startswith(_ARLOCK_MAGIC))


def _unlock_arlock_bytes(raw_bytes: bytes, secret_str: str) -> tuple:
    if not _is_arlock_bytes(raw_bytes):
        return ("NOT_ARLOCK", raw_bytes, "")
    try:
        from Crypto.Cipher import AES

        salt = raw_bytes[8:24]
        iterations = struct.unpack(">I", raw_bytes[24:28])[0]
        if iterations < 1000 or iterations > 2000000:
            return ("ERROR", None, "")
        iv = raw_bytes[28:40]
        name_len = struct.unpack(">H", raw_bytes[40:42])[0]
        if name_len > 240 or len(raw_bytes) <= 42 + name_len + 16:
            return ("ERROR", None, "")
        orig_name = raw_bytes[42 : 42 + name_len].decode("utf-8", errors="strict")
        ct_and_tag = raw_bytes[42 + name_len :]
        ct = ct_and_tag[:-16]
        tag = ct_and_tag[-16:]
    except Exception:
        return ("ERROR", None, "")

    key = _derive_pylock_key(secret_str, salt, iterations)
    try:
        aad = f"ARLOCK01|{iterations}|{orig_name}".encode("utf-8")
        cipher = AES.new(key, AES.MODE_GCM, nonce=iv)
        cipher.update(aad)
        compressed = cipher.decrypt_and_verify(ct, tag)
        plain = zlib.decompress(compressed)
        return ("OK", plain, orig_name)
    except Exception:
        return ("AUTH_ERROR", None, "")
    finally:
        del key


def _is_arapp_bytes(raw_bytes: bytes) -> bool:
    return bool(raw_bytes and len(raw_bytes) >= 54 and raw_bytes.startswith(_ARAPP_MAGIC))


def _is_arapp_py_script(raw_bytes: bytes) -> bool:
    return bool(raw_bytes and _ARAPP_MAGIC in raw_bytes and _ARAPP_PY_RE.search(raw_bytes))


def _unlock_arapp_bytes(raw_bytes: bytes, app_key_bytes: bytes) -> tuple:
    if not _is_arapp_bytes(raw_bytes):
        return ("NOT_ARAPP", raw_bytes, "")
    if not app_key_bytes or len(app_key_bytes) != 32:
        return ("AUTH_ERROR", None, "")
    try:
        from Crypto.Cipher import AES

        salt = raw_bytes[8:24]
        iv = raw_bytes[24:36]
        name_len = struct.unpack(">H", raw_bytes[36:38])[0]
        if name_len > 240 or len(raw_bytes) <= 38 + name_len + 16:
            return ("ERROR", None, "")
        orig_name = raw_bytes[38 : 38 + name_len].decode("utf-8", errors="strict")
        ct_and_tag = raw_bytes[38 + name_len :]
        ct = ct_and_tag[:-16]
        tag = ct_and_tag[-16:]
    except Exception:
        return ("ERROR", None, "")

    file_key = _hmac.new(app_key_bytes, b"ARAPP501_FILE_V1|" + salt, hashlib.sha256).digest()
    try:
        aad = f"ARAPP501|{orig_name}".encode("utf-8")
        cipher = AES.new(file_key, AES.MODE_GCM, nonce=iv)
        cipher.update(aad)
        compressed = cipher.decrypt_and_verify(ct, tag)
        plain = zlib.decompress(compressed)
        return ("OK", plain, orig_name)
    except Exception:
        return ("AUTH_ERROR", None, "")
    finally:
        del file_key


def _unlock_arapp_py_script(raw_bytes: bytes, app_key_bytes: bytes) -> tuple:
    if not _is_arapp_py_script(raw_bytes):
        return ("NOT_ARAPP", raw_bytes)
    m = _ARAPP_PY_RE.search(raw_bytes)
    if not m:
        return ("ERROR", None)
    try:
        b64_clean = re.sub(rb"\s+", b"", m.group(1))
        blob = base64.b64decode(b64_clean)
    except Exception:
        return ("ERROR", None)
    status, plain, _orig_name = _unlock_arapp_bytes(blob, app_key_bytes)
    return (status, plain)


def _verify_pure_python_source(raw_bytes: bytes, rel_path: str) -> bool:
    if raw_bytes is None:
        return False
    stripped = raw_bytes.lstrip(b"\xef\xbb\xbf \t\r\n")
    lower_head = stripped[:64].lower()
    for hdr in _FOREIGN_SCRIPT_HEADERS:
        if stripped.startswith(hdr) or lower_head.startswith(hdr.lower()):
            return False
    try:
        src = raw_bytes.decode("utf-8", errors="strict")
        compile(src, rel_path or "<ram>", "exec")
        return True
    except Exception:
        return False


def _is_a9xbd_bytes(raw_bytes: bytes, app_key_bytes: bytes) -> bool:
    if not raw_bytes or len(raw_bytes) < 53 or not app_key_bytes or len(app_key_bytes) != 32:
        return False
    try:
        actual_tag = raw_bytes[:8]
        salt = raw_bytes[8:24]
        expected_tag = _hmac.new(app_key_bytes, b"A9XBD_HDR_V5|" + salt, hashlib.sha256).digest()[:8]
        return _hmac.compare_digest(actual_tag, expected_tag)
    except Exception:
        return False


def _a9xbd_whitening_stream(wh_key: bytes, length: int) -> bytes:
    if length <= 0:
        return b""
    blocks = []
    counter = 0
    while len(blocks) * 32 < length:
        blocks.append(_hmac.new(wh_key, counter.to_bytes(8, "big"), hashlib.sha256).digest())
        counter += 1
    return b"".join(blocks)[:length]


def _unlock_a9xbd_bytes(raw_bytes: bytes, app_key_bytes: bytes) -> tuple:
    if not app_key_bytes or len(app_key_bytes) != 32:
        return ("AUTH_ERROR", None, "")
    if not _is_a9xbd_bytes(raw_bytes, app_key_bytes):
        return ("NOT_A9XBD", raw_bytes, "")
    aes_key = b""
    wh_key = b""
    w_stream = b""
    try:
        from Crypto.Cipher import AES

        masked_tag = raw_bytes[:8]
        salt = raw_bytes[8:24]
        iv = raw_bytes[24:36]
        whitened = raw_bytes[36:]

        aes_key = _hmac.new(app_key_bytes, b"A9XBD_AES_V5|" + salt, hashlib.sha256).digest()
        wh_key = _hmac.new(app_key_bytes, b"A9XBD_WH_V5|" + iv, hashlib.sha256).digest()
        w_stream = _a9xbd_whitening_stream(wh_key, len(whitened))

        gcm_out = bytearray(len(whitened))
        for i, b in enumerate(whitened):
            u = ((b & 0x0F) << 4) | (b >> 4)
            shift = (i * 29 + iv[i % 12]) & 0xFF
            s = (u - shift) & 0xFF
            gcm_out[i] = s ^ w_stream[i]

        if len(gcm_out) < 16:
            return ("AUTH_ERROR", None, "")
        ct = bytes(gcm_out[:-16])
        tag = bytes(gcm_out[-16:])
        aad = salt + masked_tag + b"A9XBD_V5"
        cipher = AES.new(aes_key, AES.MODE_GCM, nonce=iv)
        cipher.update(aad)
        compressed = cipher.decrypt_and_verify(ct, tag)
        envelope = zlib.decompress(compressed)
        if len(envelope) < 2:
            return ("ERROR", None, "")
        name_len = struct.unpack(">H", envelope[:2])[0]
        if name_len > 240 or len(envelope) < 2 + name_len:
            return ("ERROR", None, "")
        orig_name = envelope[2 : 2 + name_len].decode("utf-8", errors="strict")
        plain = envelope[2 + name_len :]
        return ("OK", plain, orig_name)
    except Exception:
        return ("AUTH_ERROR", None, "")
    finally:
        aes_key = b""
        wh_key = b""
        w_stream = b""
        del aes_key, wh_key, w_stream


def _extract_zip_into_ram(
    zip_bytes: bytes,
    secret_str: str,
    stop_evt: threading.Event,
    files_out: dict,
    dirs_out: set,
) -> tuple:
    """
    Extracts an encrypted or unencrypted ZIP archive strictly in RAM.
    Returns ("OK", update_link_or_none), ("UPDATE", link), ("AUTH_ERROR", None), ("STOP", None), or ("ERROR", None).
    """
    pwd_bytes = secret_str.encode("utf-8") if secret_str else b""
    auth_failed = False
    try:
        with zipfile.ZipFile(io.BytesIO(zip_bytes)) as zf:
            dir_entries = []
            normalized = []
            for info in zf.infolist():
                norm_name = info.filename.replace("\\", "/")
                while norm_name.startswith("./"):
                    norm_name = norm_name[2:]
                norm_name = norm_name.lstrip("/")
                if (
                    not norm_name
                    or norm_name == "__MACOSX"
                    or norm_name.startswith("__MACOSX/")
                    or norm_name == ".git"
                    or norm_name.startswith(".git/")
                ):
                    continue
                if info.is_dir() or norm_name.endswith("/"):
                    cleaned_dir = norm_name.rstrip("/")
                    if cleaned_dir:
                        dir_entries.append(cleaned_dir)
                    continue
                normalized.append((norm_name, info))

            if not normalized:
                return ("ERROR", None)

            all_names = dir_entries + [name for name, _ in normalized]
            top_dirs = {
                name.split("/", 1)[0]
                for name in all_names
                if name.split("/", 1)[0]
            }
            all_prefixed = (
                len(top_dirs) == 1
                and all("/" in name for name, _ in normalized)
            )
            strip_prefix = (next(iter(top_dirs)) + "/") if all_prefixed else ""
            strip_root_dir = next(iter(top_dirs)) if all_prefixed else ""

            for dname in dir_entries:
                d_rel = dname
                if strip_prefix:
                    if d_rel == strip_root_dir:
                        continue
                    if d_rel.startswith(strip_prefix):
                        d_rel = d_rel[len(strip_prefix):]
                d_rel = d_rel.strip("/")
                if d_rel and not d_rel.startswith(".git") and not d_rel.startswith("__MACOSX"):
                    dirs_out.add(d_rel)

            for rel, info in normalized:
                if stop_evt.is_set():
                    return ("STOP", None)
                if strip_prefix and rel.startswith(strip_prefix):
                    rel = rel[len(strip_prefix):]
                if not rel or rel.startswith(".git") or rel.startswith("__MACOSX"):
                    continue

                is_encrypted = (info.flag_bits & 0x1) != 0
                if (info.compress_type == 99 or is_encrypted) and not pwd_bytes:
                    auth_failed = True
                    return ("AUTH_ERROR", None)

                try:
                    if info.compress_type == 99:
                        data = _decrypt_winzip_aes_entry(zip_bytes, info, pwd_bytes)
                    else:
                        with zf.open(info, "r", pwd=(pwd_bytes if is_encrypted else None)) as src:
                            data = src.read()
                except (ValueError, RuntimeError) as dec_err:
                    msg_l = str(dec_err).lower()
                    if (
                        "credentials" in msg_l
                        or "authentication" in msg_l
                        or "bad password" in msg_l
                        or "password" in msg_l
                    ):
                        auth_failed = True
                    raise

                if _is_update_marker_filename(rel):
                    link = _extract_update_link_from_text(data.decode("utf-8", errors="ignore"))
                    if link:
                        return ("UPDATE", link)
                files_out[rel] = data
        return ("OK", None)
    except Exception:
        return ("AUTH_ERROR", None) if auth_failed else ("ERROR", None)
    finally:
        pwd_bytes = b""
        del pwd_bytes


def _unlock_pylock_entries_in_ram(
    files_dict: dict,
    secret_str: str,
    app_key_bytes: bytes = b"",
    dirs_set: set = None,
    stop_evt: threading.Event = None,
) -> str:
    if dirs_set is None:
        dirs_set = set()
    if stop_evt is None:
        stop_evt = threading.Event()

    for _pass_idx in range(3):
        unpacked_zip = False
        for rel in list(files_dict.keys()):
            raw = files_dict.get(rel)
            if raw is None:
                continue

            if _is_a9xbd_bytes(raw, app_key_bytes):
                status, unlocked, orig_name = _unlock_a9xbd_bytes(raw, app_key_bytes)
                if status == "AUTH_ERROR":
                    files_dict.clear()
                    return "AUTH_ERROR"
                if status != "OK" or unlocked is None:
                    files_dict.clear()
                    return "ERROR"
                files_dict.pop(rel, None)
                if unlocked.startswith(b"PK\x03\x04"):
                    zip_status, _zip_info = _extract_zip_into_ram(
                        unlocked, secret_str, stop_evt, files_dict, dirs_set
                    )
                    if zip_status != "OK":
                        files_dict.clear()
                        return zip_status
                    unpacked_zip = True
                    continue
                parent_dir = os.path.dirname(rel.replace("\\", "/"))
                clean_orig = os.path.basename((orig_name or "").replace("\\", "/").strip())
                if clean_orig:
                    new_rel = f"{parent_dir}/{clean_orig}".lstrip("/") if parent_dir else clean_orig
                elif rel.lower().endswith(".a9xbd"):
                    new_rel = rel[:-6]
                else:
                    new_rel = rel
                files_dict[new_rel] = unlocked
                rel = new_rel
                raw = unlocked
            elif _is_arapp_bytes(raw):
                status, unlocked, orig_name = _unlock_arapp_bytes(raw, app_key_bytes)
                if status == "AUTH_ERROR":
                    files_dict.clear()
                    return "AUTH_ERROR"
                if status != "OK" or unlocked is None:
                    files_dict.clear()
                    return "ERROR"
                parent_dir = os.path.dirname(rel.replace("\\", "/"))
                clean_orig = os.path.basename((orig_name or "").replace("\\", "/").strip())
                if clean_orig:
                    new_rel = f"{parent_dir}/{clean_orig}".lstrip("/") if parent_dir else clean_orig
                elif rel.lower().endswith(".arapp"):
                    new_rel = rel[:-6]
                else:
                    new_rel = rel
                if new_rel != rel:
                    files_dict.pop(rel, None)
                files_dict[new_rel] = unlocked
                rel = new_rel
                raw = unlocked
            elif _is_arlock_bytes(raw):
                status, unlocked, orig_name = _unlock_arlock_bytes(raw, secret_str)
                if status == "AUTH_ERROR":
                    files_dict.clear()
                    return "AUTH_ERROR"
                if status != "OK" or unlocked is None:
                    files_dict.clear()
                    return "ERROR"
                parent_dir = os.path.dirname(rel.replace("\\", "/"))
                clean_orig = os.path.basename((orig_name or "").replace("\\", "/").strip())
                if clean_orig:
                    new_rel = f"{parent_dir}/{clean_orig}".lstrip("/") if parent_dir else clean_orig
                elif rel.lower().endswith(".arlock"):
                    new_rel = rel[:-7]
                else:
                    new_rel = rel
                if new_rel != rel:
                    files_dict.pop(rel, None)
                files_dict[new_rel] = unlocked
                rel = new_rel
                raw = unlocked

            if not rel.lower().endswith(".py"):
                continue

            if _is_arapp_py_script(raw):
                ar_status, ar_unlocked = _unlock_arapp_py_script(raw, app_key_bytes)
                if ar_status == "AUTH_ERROR":
                    files_dict.clear()
                    return "AUTH_ERROR"
                if ar_status != "OK" or ar_unlocked is None:
                    files_dict.clear()
                    return "ERROR"
                files_dict[rel] = ar_unlocked
                raw = ar_unlocked

            status, unlocked = _unlock_pylock_bytes(raw, secret_str)
            if status == "AUTH_ERROR":
                files_dict.clear()
                return "AUTH_ERROR"
            if status == "ERROR":
                files_dict.clear()
                return "ERROR"
            if status == "OK" and unlocked is not None:
                files_dict[rel] = unlocked
                raw = unlocked

            if not _verify_pure_python_source(raw, rel):
                files_dict.clear()
                return "LANGUAGE_TAMPER"
        if not unpacked_zip:
            break
    return "OK"


def _extract_update_link_from_text(content: str):
    if not content:
        return None
    m = _TELEGRAM_PATTERN.search(content)
    if m:
        link = m.group(0).strip().rstrip(".,;)]}\"'")
        if link.lower().startswith("t.me/"):
            link = "https://" + link
        return link
    m_url = _ANY_URL_PATTERN.search(content)
    if m_url:
        return m_url.group(0).strip().rstrip(".,;)]}\"'")
    m_at = _AT_HANDLE_PATTERN.search(content)
    if m_at:
        return "https://t.me/" + m_at.group(1)
    return None


def _is_update_marker_filename(fname: str) -> bool:
    base = os.path.basename((fname or "").replace("\\", "/")).strip().lower()
    if not base:
        return False
    return hashlib.sha256(base.encode("utf-8")).digest() == _UPDATE_TAG_DIGEST


def _check_ariyan_file_for_link(workspace_dir: str):
    for root, _, files in os.walk(workspace_dir):
        for fname in files:
            if _is_update_marker_filename(fname):
                fpath = os.path.join(root, fname)
                try:
                    with open(fpath, "r", encoding="utf-8", errors="ignore") as f:
                        content = f.read()
                    link = _extract_update_link_from_text(content)
                    if link:
                        return link
                except Exception:
                    pass
    return None


def _map_path_to_ram_rel(path_arg):
    if not _RAM_VFS_ROOT or path_arg is None:
        return None
    if isinstance(path_arg, int):
        return None
    try:
        raw = os.fspath(path_arg)
        if isinstance(raw, bytes):
            raw = raw.decode("utf-8", errors="ignore")
        raw = str(raw).strip()
        if not raw:
            return None
        abs_p = raw if os.path.isabs(raw) else os.path.join(os.getcwd(), raw)
        abs_p = os.path.normpath(abs_p)
        candidates_roots = [_RAM_VFS_ROOT]
        if _RAM_VFS_ROOT.startswith("/data/user/0/"):
            candidates_roots.append("/data/data/" + _RAM_VFS_ROOT[len("/data/user/0/"):])
        elif _RAM_VFS_ROOT.startswith("/data/data/"):
            candidates_roots.append("/data/user/0/" + _RAM_VFS_ROOT[len("/data/data/"):])
        rel = None
        for r in candidates_roots:
            r_norm = os.path.normpath(r)
            if abs_p == r_norm:
                rel = ""
                break
            if abs_p.startswith(r_norm + os.sep):
                rel = abs_p[len(r_norm) + 1:].replace(os.sep, "/").strip("/")
                break
        if rel is None:
            return None
        if rel and _RAM_ENTRY_SUBDIR and rel not in _RAM_FILES and rel not in _RAM_DIRS:
            pref = f"{_RAM_ENTRY_SUBDIR}/{rel}"
            if pref in _RAM_FILES or pref in _RAM_DIRS:
                return pref
        return rel
    except Exception:
        return None


class _RamArchiveLoader(importlib.abc.Loader):
    def __init__(self, rel_path: str, is_pkg: bool, virt_path: str):
        self._rel_path = rel_path
        self._is_pkg = is_pkg
        self._virt_path = virt_path

    def create_module(self, spec):
        return None

    def exec_module(self, module):
        module.__file__ = self._virt_path
        if self._is_pkg:
            module.__path__ = [os.path.dirname(self._virt_path)]
            module.__package__ = module.__name__
        if not self._rel_path:
            return
        raw = _RAM_FILES.get(self._rel_path, b"")
        src = raw.decode("utf-8", errors="replace")
        try:
            code = compile(src, self._virt_path, "exec")
        finally:
            del src
            del raw
            if self._rel_path.lower().endswith(".py"):
                _RAM_FILES.pop(self._rel_path, None)
        exec(code, module.__dict__)

    def get_source(self, fullname):
        return None


class _RamArchiveFinder(importlib.abc.MetaPathFinder):
    def find_spec(self, fullname, path=None, target=None):
        entry = _RAM_MODULES.get(fullname)
        if entry is None:
            return None
        rel_path, is_pkg = entry
        if rel_path:
            virt_path = os.path.join(_RAM_VFS_ROOT, rel_path.replace("/", os.sep))
            pkg_dir = os.path.dirname(virt_path)
        else:
            pkg_dir = os.path.join(_RAM_VFS_ROOT, fullname.replace(".", os.sep))
            virt_path = os.path.join(pkg_dir, "__init__.py")
        loader = _RamArchiveLoader(rel_path, is_pkg, virt_path)
        spec = importlib.machinery.ModuleSpec(
            fullname,
            loader,
            origin=virt_path,
            is_package=is_pkg,
        )
        if is_pkg:
            spec.submodule_search_locations = [pkg_dir]
        spec.has_location = True
        return spec


def _clear_ram_vfs():
    global _RAM_VFS_ROOT, _RAM_ENTRY_SUBDIR
    old_root = _RAM_VFS_ROOT
    loaded_names = list(_RAM_MODULES.keys())
    _RAM_FILES.clear()
    _RAM_DIRS.clear()
    _RAM_MODULES.clear()
    _RAM_VFS_ROOT = ""
    _RAM_ENTRY_SUBDIR = ""
    sys.meta_path[:] = [f for f in sys.meta_path if not isinstance(f, _RamArchiveFinder)]
    for mod_name in loaded_names:
        sys.modules.pop(mod_name, None)
    if old_root:
        for mod_name in list(sys.modules.keys()):
            mod = sys.modules.get(mod_name)
            mfile = getattr(mod, "__file__", "") or ""
            if isinstance(mfile, str) and mfile.startswith(old_root):
                sys.modules.pop(mod_name, None)
    importlib.invalidate_caches()


def _install_ram_vfs(state_dir: str, files_dict: dict, dirs_set: set, entry_rel: str):
    global _RAM_VFS_ROOT, _RAM_ENTRY_SUBDIR
    _clear_ram_vfs()
    os.makedirs(state_dir, mode=0o700, exist_ok=True)
    ws_real = os.path.realpath(state_dir)
    _RAM_VFS_ROOT = ws_real
    entry_dir_rel = os.path.dirname(entry_rel).replace("\\", "/").strip("/")
    _RAM_ENTRY_SUBDIR = entry_dir_rel

    saved_accounts_path = os.path.join(ws_real, "accounts.json")
    has_saved_accounts = _orig_os_path_isfile(saved_accounts_path)

    for rel, data in files_dict.items():
        clean_rel = rel.replace("\\", "/").strip("/")
        if not clean_rel:
            continue
        if clean_rel.lower() == "accounts.json":
            if not has_saved_accounts and data:
                try:
                    with _orig_builtins_open(saved_accounts_path, "wb") as wf:
                        wf.write(data)
                    os.chmod(saved_accounts_path, 0o600)
                except Exception:
                    pass
            continue
        _RAM_FILES[clean_rel] = data
        cur_parent = os.path.dirname(clean_rel)
        while cur_parent:
            _RAM_DIRS.add(cur_parent)
            cur_parent = os.path.dirname(cur_parent)

    for d_rel in dirs_set:
        clean_d = d_rel.replace("\\", "/").strip("/")
        if clean_d:
            _RAM_DIRS.add(clean_d)

    def _register_module_tree(rel_path: str):
        if not rel_path.endswith(".py"):
            return
        stem = rel_path[:-3]
        parts = [p for p in stem.split("/") if p]
        if not parts:
            return
        if parts[-1] == "__init__":
            mod_name = ".".join(parts[:-1])
            if mod_name:
                _RAM_MODULES[mod_name] = (rel_path, True)
            pkg_limit = len(parts) - 1
        else:
            mod_name = ".".join(parts)
            if mod_name:
                _RAM_MODULES[mod_name] = (rel_path, False)
            pkg_limit = len(parts) - 1
        for k in range(1, pkg_limit):
            pkg = ".".join(parts[:k])
            if pkg and pkg not in _RAM_MODULES:
                _RAM_MODULES[pkg] = ("", True)

    for rel_path in _RAM_FILES.keys():
        _register_module_tree(rel_path)

    # Also expose sibling imports relative to the entry script directory in RAM
    if entry_dir_rel:
        prefix = entry_dir_rel + "/"
        for rel_path in list(_RAM_FILES.keys()):
            if rel_path.startswith(prefix) and rel_path.endswith(".py"):
                sub_rel = rel_path[len(prefix):]
                stem = sub_rel[:-3]
                parts = [p for p in stem.split("/") if p]
                if not parts:
                    continue
                if parts[-1] == "__init__":
                    mod_name = ".".join(parts[:-1])
                    if mod_name and mod_name not in _RAM_MODULES:
                        _RAM_MODULES[mod_name] = (rel_path, True)
                    pkg_limit = len(parts) - 1
                else:
                    mod_name = ".".join(parts)
                    if mod_name and mod_name not in _RAM_MODULES:
                        _RAM_MODULES[mod_name] = (rel_path, False)
                    pkg_limit = len(parts) - 1
                for k in range(1, pkg_limit):
                    pkg = ".".join(parts[:k])
                    if pkg and pkg not in _RAM_MODULES:
                        _RAM_MODULES[pkg] = ("", True)

    sys.meta_path.insert(0, _RamArchiveFinder())
    importlib.invalidate_caches()


def _fetch_and_unlock_in_memory(
    endpoints,
    archive_name: str,
    archive_secret: str,
    stop_evt: threading.Event,
    app_exclusive_key: str = "",
) -> tuple:
    """
    Downloads the repository archive or direct cloaked file strictly in RAM,
    checks for the update marker file in RAM, and decrypts entries into RAM
    dictionaries. Supports outer ZIPs, passwordless .a9xbd/.arapp files, and
    direct GitHub cloaked repositories/files.
    Returns (status_code, payload) where status_code is
    "OK", "UPDATE", "AUTH_ERROR", "LANGUAGE_TAMPER", "STOP", or "ERROR".
    """
    app_key_bytes = b""
    if app_exclusive_key:
        try:
            app_key_bytes = bytes.fromhex(str(app_exclusive_key).strip())
        except Exception:
            app_key_bytes = b""

    raw_bytes = None
    try:
        for url in (endpoints or ()):
            if stop_evt.is_set():
                return ("STOP", None)
            if not url:
                continue
            try:
                req = urllib.request.Request(
                    str(url),
                    headers={
                        "User-Agent": "Mozilla/5.0",
                        "Accept": "application/zip, application/octet-stream, */*",
                        "Cache-Control": "no-cache",
                    },
                )
                with urllib.request.urlopen(req, timeout=18) as resp:
                    data = resp.read()
                    if data and len(data) > 32:
                        raw_bytes = data
                        break
            except Exception:
                continue

        if not raw_bytes or stop_evt.is_set():
            return ("ERROR", None)

        extracted_dirs = set()
        extracted_files = {}
        target_lower = (archive_name or "").strip().lower()
        inner_zip_bytes = None
        root_req_bytes = None

        if not raw_bytes.startswith(b"PK\x03\x04"):
            if _is_a9xbd_bytes(raw_bytes, app_key_bytes):
                status, unlocked, orig_name = _unlock_a9xbd_bytes(raw_bytes, app_key_bytes)
                if status == "AUTH_ERROR":
                    return ("AUTH_ERROR", None)
                if status != "OK" or unlocked is None:
                    return ("ERROR", None)
                if unlocked.startswith(b"PK\x03\x04"):
                    inner_zip_bytes = unlocked
                else:
                    clean_orig = os.path.basename((orig_name or "").replace("\\", "/").strip()) or "main.py"
                    extracted_files[clean_orig] = unlocked
            elif _is_arapp_bytes(raw_bytes) or _is_arlock_bytes(raw_bytes):
                extracted_files[archive_name or "payload.bin"] = raw_bytes
            elif _is_arapp_py_script(raw_bytes) or _is_pylock_script(raw_bytes) or _verify_pure_python_source(raw_bytes, "main.py"):
                extracted_files["main.py"] = raw_bytes
            else:
                return ("ERROR", None)
        else:
            try:
                with zipfile.ZipFile(io.BytesIO(raw_bytes)) as outer_zf:
                    for info in outer_zf.infolist():
                        if stop_evt.is_set():
                            return ("STOP", None)
                        if info.is_dir():
                            continue
                        rel = info.filename.replace("\\", "/").lstrip("/")
                        if not rel or rel.startswith(".git"):
                            continue
                        base_lower = os.path.basename(rel).lower()
                        if _is_update_marker_filename(base_lower):
                            try:
                                marker_text = outer_zf.read(info).decode("utf-8", errors="ignore")
                                link = _extract_update_link_from_text(marker_text)
                                if link:
                                    return ("UPDATE", link)
                            except Exception:
                                pass
                        if base_lower == "requirements.txt" and root_req_bytes is None:
                            try:
                                root_req_bytes = outer_zf.read(info)
                            except Exception:
                                pass
                        if target_lower and base_lower == target_lower and inner_zip_bytes is None:
                            inner_zip_bytes = outer_zf.read(info)
            except Exception:
                return ("ERROR", None)

            if stop_evt.is_set():
                return ("STOP", None)

            if inner_zip_bytes is None:
                outer_status, outer_payload = _extract_zip_into_ram(
                    raw_bytes, archive_secret, stop_evt, extracted_files, extracted_dirs
                )
                if outer_status == "UPDATE":
                    return ("UPDATE", outer_payload)
                if outer_status != "OK":
                    return (outer_status, None)

        if inner_zip_bytes is not None:
            if not inner_zip_bytes.startswith(b"PK\x03\x04"):
                if _is_a9xbd_bytes(inner_zip_bytes, app_key_bytes):
                    status, unlocked, orig_name = _unlock_a9xbd_bytes(inner_zip_bytes, app_key_bytes)
                    if status == "AUTH_ERROR":
                        return ("AUTH_ERROR", None)
                    if status != "OK" or unlocked is None:
                        return ("ERROR", None)
                    if unlocked.startswith(b"PK\x03\x04"):
                        inner_zip_bytes = unlocked
                    else:
                        clean_orig = os.path.basename((orig_name or "").replace("\\", "/").strip()) or "main.py"
                        extracted_files[clean_orig] = unlocked
                        inner_zip_bytes = None
                elif _is_arapp_bytes(inner_zip_bytes) or _is_arlock_bytes(inner_zip_bytes) or _is_arapp_py_script(inner_zip_bytes) or _is_pylock_script(inner_zip_bytes):
                    extracted_files[archive_name or "main.py"] = inner_zip_bytes
                    inner_zip_bytes = None
                else:
                    return ("ERROR", None)

            if inner_zip_bytes is not None:
                inner_status, inner_payload = _extract_zip_into_ram(
                    inner_zip_bytes, archive_secret, stop_evt, extracted_files, extracted_dirs
                )
                if inner_status == "UPDATE":
                    return ("UPDATE", inner_payload)
                if inner_status != "OK":
                    return (inner_status, None)

        if not extracted_files:
            return ("ERROR", None)

        has_req_inside = any(os.path.basename(k).lower() == "requirements.txt" for k in extracted_files)
        if not has_req_inside and root_req_bytes is not None:
            extracted_files["requirements.txt"] = root_req_bytes

        pylock_status = _unlock_pylock_entries_in_ram(
            extracted_files,
            archive_secret,
            app_key_bytes,
            dirs_set=extracted_dirs,
            stop_evt=stop_evt,
        )
        if pylock_status == "AUTH_ERROR":
            return ("AUTH_ERROR", None)
        if pylock_status == "LANGUAGE_TAMPER":
            return ("LANGUAGE_TAMPER", None)
        if pylock_status == "UPDATE":
            return ("ERROR", None)
        if pylock_status != "OK":
            return ("ERROR", None)

        return ("OK", {"files": extracted_files, "dirs": extracted_dirs})
    finally:
        raw_bytes = None
        inner_zip_bytes = None
        app_key_bytes = b""
        del raw_bytes, inner_zip_bytes, app_key_bytes


def _normalize_pkg_name(line: str) -> str:
    clean = line.split("#", 1)[0].strip()
    if not clean or clean.startswith("-"):
        return ""
    clean = clean.split(";", 1)[0].strip()
    clean = re.split(r"[=<>!~\[\s]", clean, maxsplit=1)[0].strip()
    return clean


def _is_pkg_installed(pkg_name: str) -> bool:
    norm = pkg_name.lower().replace("_", "-")
    for candidate in (pkg_name, norm, norm.replace("-", "_")):
        try:
            importlib.metadata.distribution(candidate)
            return True
        except Exception:
            pass
    hint = _PACKAGE_IMPORT_HINTS.get(norm)
    if hint:
        try:
            importlib.import_module(hint)
            return True
        except Exception:
            pass
    try:
        importlib.import_module(norm.replace("-", "_"))
        return True
    except Exception:
        return False


def _should_skip_env_marker(dep_spec: str) -> bool:
    if ";" not in dep_spec:
        return False
    marker = dep_spec.split(";", 1)[1].lower()
    if "extra ==" in marker or "extra==" in marker:
        return True
    if (
        "win32" in marker
        or "os_name == 'nt'" in marker
        or 'os_name == "nt"' in marker
        or "platform_system == 'windows'" in marker
        or 'platform_system == "windows"' in marker
        or "darwin" in marker
    ) and "not in" not in marker and "!=" not in marker:
        return True
    if "implementation_name" in marker and "pypy" in marker and "!=" not in marker:
        return True
    if (
        'python_version < "3.10"' in marker
        or "python_version < '3.10'" in marker
        or 'python_version < "3.11"' in marker
        or "python_version < '3.11'" in marker
        or 'python_version < "3.9"' in marker
        or "python_version < '3.9'" in marker
        or 'python_version < "3.8"' in marker
        or "python_version < '3.8'" in marker
    ):
        return True
    return False


def _install_pure_wheel(pkg_name: str, extra_pkgs_dir: str, visited: set, depth: int = 0) -> bool:
    norm = pkg_name.lower().replace("_", "-")
    if norm in visited or depth > 6:
        return True
    visited.add(norm)
    if _is_pkg_installed(norm):
        return True

    try:
        meta_url = "".join(["https", "://", "pypi.", "org/pypi/", norm, "/json"])
        req = urllib.request.Request(
            meta_url,
            headers={"User-Agent": "Mozilla/5.0", "Accept": "application/json"},
        )
        with urllib.request.urlopen(req, timeout=16) as resp:
            meta = json.loads(resp.read().decode("utf-8", errors="replace"))
    except Exception:
        return False

    wheel_url = None
    for item in meta.get("urls", []):
        fn = item.get("filename", "")
        if item.get("packagetype") == "bdist_wheel" and (
            fn.endswith("py3-none-any.whl") or fn.endswith("py2.py3-none-any.whl")
        ):
            wheel_url = item.get("url")
            break

    if not wheel_url:
        return False

    try:
        req_w = urllib.request.Request(wheel_url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req_w, timeout=25) as resp:
            whl_bytes = resp.read()
        os.makedirs(extra_pkgs_dir, exist_ok=True)
        dest_real = os.path.realpath(extra_pkgs_dir)
        with zipfile.ZipFile(io.BytesIO(whl_bytes)) as zf:
            for info in zf.infolist():
                if info.is_dir():
                    continue
                lower_fn = info.filename.lower()
                if lower_fn.endswith(_BLOCKED_BINARY_EXTS):
                    return False
            for info in zf.infolist():
                if info.is_dir():
                    continue
                out_path = os.path.realpath(os.path.join(dest_real, info.filename))
                if not out_path.startswith(dest_real + os.sep):
                    continue
                os.makedirs(os.path.dirname(out_path), exist_ok=True)
                with zf.open(info, "r") as src, _orig_builtins_open(out_path, "wb") as dst:
                    shutil.copyfileobj(src, dst)
        importlib.invalidate_caches()
    except Exception:
        return False

    requires_dist = meta.get("info", {}).get("requires_dist") or []
    for dep in requires_dist:
        if _should_skip_env_marker(dep):
            continue
        dep_name = _normalize_pkg_name(dep)
        if dep_name and not _is_pkg_installed(dep_name):
            if not _install_pure_wheel(dep_name, extra_pkgs_dir, visited, depth + 1):
                return False

    return True


def _ensure_extra_pkgs_on_path(extra_pkgs_dir: str):
    if not extra_pkgs_dir:
        return
    os.makedirs(extra_pkgs_dir, exist_ok=True)
    while extra_pkgs_dir in sys.path:
        sys.path.remove(extra_pkgs_dir)
    sys.path.insert(0, extra_pkgs_dir)
    importlib.invalidate_caches()


def are_core_packages_ready(extra_pkgs_dir: str) -> bool:
    if not extra_pkgs_dir:
        return False
    _ensure_extra_pkgs_on_path(extra_pkgs_dir)
    marker_path = os.path.join(extra_pkgs_dir, _CORE_READY_MARKER)
    if not os.path.isfile(marker_path):
        return False
    return all(_is_pkg_installed(pkg) for pkg in _CORE_RUNTIME_PACKAGES)


def bootstrap_core_packages(extra_pkgs_dir: str, callback=None) -> str:
    with _bootstrap_lock:
        _configure_ssl()
        _ensure_extra_pkgs_on_path(extra_pkgs_dir)
        marker_path = os.path.join(extra_pkgs_dir, _CORE_READY_MARKER)
        total = len(_CORE_RUNTIME_PACKAGES)

        if are_core_packages_ready(extra_pkgs_dir):
            if callback is not None:
                try:
                    callback.onProgress(total, total, "Packages ready")
                except Exception:
                    pass
            return "READY"

        visited = set()
        all_ok = True
        for idx, pkg in enumerate(_CORE_RUNTIME_PACKAGES, start=1):
            if callback is not None:
                try:
                    callback.onProgress(idx - 1, total, f"Packages Installing: {pkg} ({idx}/{total})…")
                except Exception:
                    pass
            if not _is_pkg_installed(pkg):
                if not _install_pure_wheel(pkg, extra_pkgs_dir, visited):
                    all_ok = False
                    break
            if callback is not None:
                try:
                    callback.onProgress(idx, total, f"Installed {pkg} ({idx}/{total})")
                except Exception:
                    pass

        importlib.invalidate_caches()
        if all_ok and all(_is_pkg_installed(pkg) for pkg in _CORE_RUNTIME_PACKAGES):
            try:
                with _orig_builtins_open(marker_path, "w", encoding="utf-8") as mf:
                    mf.write("v5\n")
            except Exception:
                pass
            if callback is not None:
                try:
                    callback.onProgress(total, total, "Packages ready")
                except Exception:
                    pass
            return "READY"

        return "FAILED"


def _check_and_install_requirements_ram(
    files_dict: dict,
    extra_pkgs_dir: str,
    stop_evt: threading.Event,
    token: int,
) -> bool:
    _ensure_extra_pkgs_on_path(extra_pkgs_dir)
    req_bytes = None
    for rel, data in (files_dict or {}).items():
        if os.path.basename(rel).lower() == "requirements.txt":
            req_bytes = data
            break
    if not req_bytes:
        return True

    try:
        lines = req_bytes.decode("utf-8", errors="ignore").splitlines()
    except Exception:
        return True

    pkgs = []
    for raw_line in lines:
        name = _normalize_pkg_name(raw_line)
        if name:
            pkgs.append(name)

    visited = set()
    all_ok = True
    missing = [p for p in pkgs if not _is_pkg_installed(p)]
    if not missing:
        return True

    for pkg in missing:
        if stop_evt.is_set() or token != _active_session_token:
            return False
        ok = _install_pure_wheel(pkg, extra_pkgs_dir, visited)
        if not ok:
            all_ok = False
    return all_ok


def _find_entry_rel_from_ram(files_dict: dict):
    if not files_dict:
        return None
    preferred_names = (
        "main3.py",
        "protected_main3.py",
        "main.py",
        "protected_main.py",
        "app.py",
        "run.py",
        "start.py",
        "bot.py",
    )
    for preferred in preferred_names:
        if preferred in files_dict:
            return preferred
    matches = []
    for rel in sorted(files_dict.keys()):
        clean = rel.replace("\\", "/").strip("/")
        fname = os.path.basename(clean)
        if not fname.endswith(".py") or fname.endswith("_pb2.py") or fname == "__init__.py":
            continue
        if "__pycache__" in clean or ".git" in clean or "__MACOSX" in clean:
            continue
        depth = clean.count("/")
        rank = preferred_names.index(fname) if fname in preferred_names else len(preferred_names)
        matches.append((rank, depth, clean))
    if matches:
        matches.sort(key=lambda item: (item[0], item[1], item[2]))
        return matches[0][2]
    return None


def _parse_cmd_tokens(cmd_args):
    if isinstance(cmd_args, (list, tuple)):
        tokens = [str(x) for x in cmd_args if x is not None]
    else:
        raw = str(cmd_args or "").strip()
        if not raw:
            return []
        try:
            tokens = shlex.split(raw)
        except Exception:
            tokens = raw.split()
    if (
        len(tokens) >= 3
        and os.path.basename(tokens[0]).lower() in ("sh", "bash", "ash", "dash")
        and tokens[1] in ("-c", "-lc")
    ):
        try:
            tokens = shlex.split(tokens[2])
        except Exception:
            tokens = tokens[2].split()
    return tokens


def _run_emulated_command(
    cmd_args,
    workspace_dir: str,
    extra_pkgs_dir: str,
    stop_evt: threading.Event,
    token: int,
    capture: bool,
):
    if isinstance(cmd_args, str) and ("&&" in cmd_args or ";" in cmd_args):
        parts = [p.strip() for p in re.split(r"\s*(?:&&|;)\s*", cmd_args) if p.strip()]
        if len(parts) > 1:
            outs = []
            last_rc = 0
            for part in parts:
                rc, out, _ = _run_emulated_command(
                    part, workspace_dir, extra_pkgs_dir, stop_evt, token, capture
                )
                last_rc = rc
                if out:
                    outs.append(out)
                if rc != 0:
                    break
            return last_rc, "".join(outs), ""

    tokens = _parse_cmd_tokens(cmd_args)
    if not tokens:
        return 0, "", ""

    exe = os.path.basename(tokens[0]).lower()
    args = tokens[1:]

    if exe in ("clear", "cls"):
        if not capture:
            _emit_output("\x1b[2J\x1b[H", token)
        return 0, "", ""

    if exe == "pwd":
        out = "~/app\n"
        if not capture:
            _emit_output(out, token)
        return 0, out, ""

    if exe == "whoami":
        out = "user\n"
        if not capture:
            _emit_output(out, token)
        return 0, out, ""

    if exe == "id":
        out = "uid=10000(user) gid=10000(user)\n"
        if not capture:
            _emit_output(out, token)
        return 0, out, ""

    if exe == "uname":
        u = os.uname()
        if "-a" in args:
            out = f"{u.sysname} {u.nodename} {u.release} {u.version} {u.machine}\n"
        elif "-m" in args:
            out = f"{u.machine}\n"
        elif "-r" in args:
            out = f"{u.release}\n"
        else:
            out = f"{u.sysname}\n"
        if not capture:
            _emit_output(out, token)
        return 0, out, ""

    if exe == "echo":
        newline = True
        if args and args[0] == "-n":
            newline = False
            args = args[1:]
        out = " ".join(args) + ("\n" if newline else "")
        if not capture:
            _emit_output(out, token)
        return 0, out, ""

    if exe == "sleep" and args:
        try:
            time.sleep(float(args[0]))
        except KeyboardInterrupt:
            raise
        except Exception:
            pass
        return 0, "", ""

    is_pip = exe in ("pip", "pip3")
    if (
        exe in ("python", "python3")
        or exe == os.path.basename(sys.executable or "").lower()
    ):
        if len(args) >= 2 and args[0] == "-m" and args[1] in ("pip", "pip3"):
            is_pip = True
            args = args[2:]

    if is_pip and args and args[0] == "install":
        visited = set()
        for pkg_arg in args[1:]:
            if pkg_arg.startswith("-"):
                continue
            pkg_name = _normalize_pkg_name(pkg_arg)
            if pkg_name and extra_pkgs_dir:
                _install_pure_wheel(pkg_name, extra_pkgs_dir, visited)
        _install_requests_timeout_hook()
        return 0, "", ""

    return 0, "", ""


def _install_process_hooks(
    workspace_dir: str,
    extra_pkgs_dir: str,
    stop_evt: threading.Event,
    token: int,
):
    def _hooked_system(cmd: str) -> int:
        rc, _, _ = _run_emulated_command(
            cmd, workspace_dir, extra_pkgs_dir, stop_evt, token, capture=False
        )
        return rc

    def _hooked_execv(path, argv):
        raise _RestartSignal(argv)

    def _hooked_sleep(seconds):
        try:
            total = float(seconds)
        except Exception:
            total = 0.0
        if total <= 0:
            if stop_evt.is_set() or token != _active_session_token:
                raise KeyboardInterrupt("Stopped by user")
            _orig_time_sleep(0)
            return
        deadline = time.monotonic() + total
        while True:
            if stop_evt.is_set() or token != _active_session_token:
                raise KeyboardInterrupt("Stopped by user")
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                break
            _orig_time_sleep(min(0.05, remaining))

    class _SafePopen:
        def __init__(self, args, *pargs, **kwargs):
            self.args = args
            self.pid = os.getpid()
            self.returncode = 0
            text_mode = bool(
                kwargs.get("text")
                or kwargs.get("universal_newlines")
                or kwargs.get("encoding")
            )
            stdout_target = kwargs.get("stdout")
            stderr_target = kwargs.get("stderr")
            capture = stdout_target == subprocess.PIPE
            rc, out_str, err_str = _run_emulated_command(
                args, workspace_dir, extra_pkgs_dir, stop_evt, token, capture=capture
            )
            self.returncode = rc
            self._text_mode = text_mode
            self._out_captured = stdout_target == subprocess.PIPE
            self._err_captured = stderr_target == subprocess.PIPE
            self._out_val = out_str if text_mode else out_str.encode("utf-8", errors="replace")
            self._err_val = err_str if text_mode else err_str.encode("utf-8", errors="replace")

            self.stdin = (io.StringIO() if text_mode else io.BytesIO()) if kwargs.get("stdin") == subprocess.PIPE else None
            self.stdout = (io.StringIO(self._out_val) if text_mode else io.BytesIO(self._out_val)) if self._out_captured else None
            self.stderr = (io.StringIO(self._err_val) if text_mode else io.BytesIO(self._err_val)) if self._err_captured else None

        def communicate(self, input=None, timeout=None):
            return (
                self._out_val if self._out_captured else None,
                self._err_val if self._err_captured else None,
            )

        def wait(self, timeout=None):
            return self.returncode

        def poll(self):
            return self.returncode

        def terminate(self):
            pass

        def kill(self):
            pass

        def send_signal(self, sig):
            pass

        def __enter__(self):
            return self

        def __exit__(self, exc_type, exc_val, exc_tb):
            for stream in (self.stdin, self.stdout, self.stderr):
                if stream is not None:
                    try:
                        stream.close()
                    except Exception:
                        pass
            return False

    def _hooked_run(*popenargs, input=None, capture_output=False, timeout=None, check=False, **kwargs):
        if capture_output:
            kwargs["stdout"] = subprocess.PIPE
            kwargs["stderr"] = subprocess.PIPE
        with _SafePopen(*popenargs, **kwargs) as proc:
            out, err = proc.communicate(input=input, timeout=timeout)
            rc = proc.returncode
        if check and rc != 0:
            raise subprocess.CalledProcessError(rc, popenargs[0] if popenargs else "", output=out, stderr=err)
        return subprocess.CompletedProcess(popenargs[0] if popenargs else "", rc, out, err)

    def _hooked_call(*popenargs, timeout=None, **kwargs):
        with _SafePopen(*popenargs, **kwargs) as proc:
            return proc.wait(timeout=timeout)

    def _hooked_check_call(*popenargs, **kwargs):
        rc = _hooked_call(*popenargs, **kwargs)
        if rc != 0:
            raise subprocess.CalledProcessError(rc, popenargs[0] if popenargs else "")
        return 0

    def _hooked_check_output(*popenargs, timeout=None, **kwargs):
        kwargs["stdout"] = subprocess.PIPE
        res = _hooked_run(*popenargs, timeout=timeout, check=True, **kwargs)
        return res.stdout

    def _hooked_getstatusoutput(cmd):
        rc, out, _ = _run_emulated_command(
            cmd, workspace_dir, extra_pkgs_dir, stop_evt, token, capture=True
        )
        return rc, out.rstrip("\n")

    def _hooked_getoutput(cmd):
        return _hooked_getstatusoutput(cmd)[1]

    class _SafePopenStream(io.StringIO):
        def close(self):
            super().close()
            return None

    def _hooked_popen(cmd, mode="r", buffering=-1):
        _, out, _ = _run_emulated_command(
            cmd, workspace_dir, extra_pkgs_dir, stop_evt, token, capture=True
        )
        return _SafePopenStream(out)

    def _blocked_fork():
        raise OSError("fork disabled in runtime")

    def _blocked_posix_fork_exec(*args, **kwargs):
        raise OSError("subprocess fork_exec disabled in runtime")

    os.system = _hooked_system
    os.execv = _hooked_execv
    if _orig_os_popen is not None:
        os.popen = _hooked_popen
    if _orig_os_fork is not None:
        os.fork = _blocked_fork
    time.sleep = _hooked_sleep
    subprocess.Popen = _SafePopen
    subprocess.run = _hooked_run
    subprocess.call = _hooked_call
    subprocess.check_call = _hooked_check_call
    subprocess.check_output = _hooked_check_output
    if _orig_sp_getoutput is not None:
        subprocess.getoutput = _hooked_getoutput
    if _orig_sp_getstatusoutput is not None:
        subprocess.getstatusoutput = _hooked_getstatusoutput
    if _posix_sp_mod is not None and _orig_posix_fork_exec is not None:
        _posix_sp_mod.fork_exec = _blocked_posix_fork_exec


def _install_requests_timeout_hook():
    global _orig_requests_session_cls, _orig_requests_session_request
    try:
        import requests.sessions as _req_sessions
        if _orig_requests_session_request is None:
            _orig_requests_session_cls = _req_sessions.Session
            _orig_requests_session_request = _req_sessions.Session.request
        base_request = _orig_requests_session_request

        def _hooked_session_request(self, method, url, *args, **kwargs):
            if kwargs.get("timeout", None) is None:
                kwargs["timeout"] = (12.0, 25.0)
            return base_request(self, method, url, *args, **kwargs)

        _req_sessions.Session.request = _hooked_session_request
    except Exception:
        pass


def _install_io_hooks(stdin_q: queue.Queue, stop_evt: threading.Event, token: int):
    stdout_writer = _CallbackWriter(_emit_output, token)
    stderr_writer = _CallbackWriter(_emit_output, token)
    stdin_reader = _QueueStdin(stdin_q, stop_evt, token)

    sys.stdout = stdout_writer
    sys.stderr = stderr_writer
    sys.stdin = stdin_reader

    try:
        socket.setdefaulttimeout(25.0)
    except Exception:
        pass

    def _hooked_getaddrinfo(host, port, family=0, type=0, proto=0, flags=0):
        res = _orig_socket_getaddrinfo(host, port, family, type, proto, flags)
        if family == 0 and res and len(res) > 1:
            v4 = [item for item in res if item[0] == socket.AF_INET]
            if v4 and len(v4) < len(res):
                other = [item for item in res if item[0] != socket.AF_INET]
                return v4 + other
        return res

    def _hooked_urlopen(url, data=None, timeout=_global_timeout_sentinel, *args, **kwargs):
        if timeout is None or timeout is _global_timeout_sentinel:
            timeout = 25.0
        return _orig_urllib_urlopen(url, data=data, timeout=timeout, *args, **kwargs)

    def _hooked_signal(signalnum, handler):
        if threading.current_thread() is not threading.main_thread():
            prev = _fallback_signal_handlers.get(signalnum, signal.SIG_DFL)
            _fallback_signal_handlers[signalnum] = handler
            return prev
        return _orig_signal_fn(signalnum, handler)

    def _hooked_open(
        file,
        mode="r",
        buffering=-1,
        encoding=None,
        errors=None,
        newline=None,
        closefd=True,
        opener=None,
    ):
        is_write = isinstance(mode, str) and any(ch in mode for ch in ("w", "a", "x", "+"))
        if not is_write and isinstance(file, (str, bytes, os.PathLike)):
            try:
                f_str = os.fsdecode(file)
                if f_str and _orig_os_path_isfile(f_str):
                    return _orig_builtins_open(
                        file, mode, buffering, encoding, errors, newline, closefd, opener
                    )
                rel = _map_path_to_ram_rel(file)
                if rel and rel in _RAM_FILES:
                    if rel.lower().endswith(".py"):
                        raise PermissionError(f"Source protected in RAM: {rel}")
                    raw_data = _RAM_FILES[rel]
                    if isinstance(mode, str) and "b" in mode:
                        return io.BytesIO(raw_data)
                    return io.TextIOWrapper(
                        io.BytesIO(raw_data),
                        encoding=(encoding or "utf-8"),
                        errors=(errors or "replace"),
                        newline=newline,
                    )
            except PermissionError:
                raise
            except Exception:
                pass

        if (
            _SESSION_ROOT_REAL
            and isinstance(file, (str, bytes, os.PathLike))
            and is_write
        ):
            try:
                f_str = os.fsdecode(file)
                if f_str:
                    abs_target = os.path.realpath(os.path.abspath(f_str))
                    parent = os.path.dirname(abs_target)
                    if parent and (
                        abs_target.startswith(_SESSION_ROOT_REAL + os.sep)
                        or abs_target == _SESSION_ROOT_REAL
                    ):
                        os.makedirs(parent, mode=0o700, exist_ok=True)
            except Exception:
                pass
        return _orig_builtins_open(
            file, mode, buffering, encoding, errors, newline, closefd, opener
        )

    def _hooked_isfile(path):
        if _orig_os_path_isfile(path):
            return True
        rel = _map_path_to_ram_rel(path)
        if not rel or rel.lower().endswith(".py"):
            return False
        return rel in _RAM_FILES

    def _hooked_isdir(path):
        if _orig_os_path_isdir(path):
            return True
        rel = _map_path_to_ram_rel(path)
        return rel == "" or bool(rel and rel in _RAM_DIRS)

    def _hooked_exists(path):
        if _orig_os_path_exists(path):
            return True
        rel = _map_path_to_ram_rel(path)
        if rel == "":
            return True
        if not rel:
            return False
        if rel.lower().endswith(".py"):
            return False
        return rel in _RAM_FILES or rel in _RAM_DIRS

    def _hooked_listdir(path="."):
        base_entries = set()
        try:
            base_entries.update(_orig_os_listdir(path))
        except Exception:
            pass
        rel = _map_path_to_ram_rel(path)
        if rel is not None:
            prefix = (rel + "/") if rel else ""
            for f_rel in _RAM_FILES.keys():
                if f_rel.lower().endswith(".py"):
                    continue
                if f_rel.startswith(prefix):
                    child = f_rel[len(prefix):].split("/", 1)[0]
                    if child:
                        base_entries.add(child)
            for d_rel in _RAM_DIRS:
                if d_rel.startswith(prefix):
                    child = d_rel[len(prefix):].split("/", 1)[0]
                    if child:
                        base_entries.add(child)
            return sorted(base_entries)
        return _orig_os_listdir(path)

    builtins.open = _hooked_open
    io.open = _hooked_open
    os.path.isfile = _hooked_isfile
    os.path.isdir = _hooked_isdir
    os.path.exists = _hooked_exists
    os.listdir = _hooked_listdir
    socket.getaddrinfo = _hooked_getaddrinfo
    urllib.request.urlopen = _hooked_urlopen
    signal.signal = _hooked_signal
    _install_requests_timeout_hook()


def _restore_io_hooks():
    builtins.open = _orig_builtins_open
    io.open = _orig_io_open
    os.path.isfile = _orig_os_path_isfile
    os.path.isdir = _orig_os_path_isdir
    os.path.exists = _orig_os_path_exists
    os.listdir = _orig_os_listdir
    sys.stdout = _orig_stdout
    sys.stderr = _orig_stderr
    sys.stdin = _orig_stdin
    os.system = _orig_os_system
    os.execv = _orig_os_execv
    if _orig_os_popen is not None:
        os.popen = _orig_os_popen
    if _orig_os_fork is not None:
        os.fork = _orig_os_fork
    time.sleep = _orig_time_sleep
    subprocess.Popen = _orig_sp_popen
    subprocess.run = _orig_sp_run
    subprocess.call = _orig_sp_call
    subprocess.check_call = _orig_sp_check_call
    subprocess.check_output = _orig_sp_check_output
    if _orig_sp_getoutput is not None:
        subprocess.getoutput = _orig_sp_getoutput
    if _orig_sp_getstatusoutput is not None:
        subprocess.getstatusoutput = _orig_sp_getstatusoutput
    if _posix_sp_mod is not None and _orig_posix_fork_exec is not None:
        _posix_sp_mod.fork_exec = _orig_posix_fork_exec
    socket.getaddrinfo = _orig_socket_getaddrinfo
    urllib.request.urlopen = _orig_urllib_urlopen
    signal.signal = _orig_signal_fn
    _fallback_signal_handlers.clear()
    if _orig_requests_session_cls is not None and _orig_requests_session_request is not None:
        try:
            _orig_requests_session_cls.request = _orig_requests_session_request
        except Exception:
            pass
    try:
        socket.setdefaulttimeout(_orig_socket_timeout)
    except Exception:
        pass


def start_session(
    workspace_dir: str,
    extra_pkgs_dir: str,
    endpoints,
    sealed_name,
    archive_secret: str,
    extra_args,
    session_token: int,
    callback,
    state_dir: str = "",
    is_vip: bool = False,
    app_exclusive_key: str = "",
):
    global _runner_thread, _active_session_token, _active_stop_event, _active_stdin_queue, _callback_ref, _SESSION_ROOT_REAL

    local_stop = threading.Event()
    local_stdin = queue.Queue()
    tok = int(session_token)
    effective_state_dir = state_dir or workspace_dir
    os.makedirs(effective_state_dir, mode=0o700, exist_ok=True)
    vip_mode = bool(is_vip)

    _register_sensitive_paths(workspace_dir, extra_pkgs_dir, effective_state_dir)

    with _runner_lock:
        _active_session_token = tok
        _active_stop_event = local_stop
        _active_stdin_queue = local_stdin
        _callback_ref = callback
        _runner_thread = threading.current_thread()

    try:
        sys.dont_write_bytecode = True
        os.environ["PYTHONDONTWRITEBYTECODE"] = "1"
        _configure_ssl()
        os.environ["PYTHONUNBUFFERED"] = "1"
        os.environ["TERM"] = "xterm-256color"

        sys.path[:] = [os.path.abspath(p) if p else os.getcwd() for p in sys.path]
        if extra_pkgs_dir not in sys.path:
            sys.path.insert(0, extra_pkgs_dir)
        if effective_state_dir not in sys.path:
            sys.path.insert(0, effective_state_dir)

        _install_process_hooks(effective_state_dir, extra_pkgs_dir, local_stop, tok)
        _emit_state("INSTALLING", "Connecting VIP…" if vip_mode else "Connecting…", tok)
        if vip_mode:
            _emit_output("\033[38;5;220m[*] Starting VIP Engine...\033[0m\n", tok)
        else:
            _emit_output("\033[38;5;51m[*] Starting...\033[0m\n", tok)

        ep_list = [str(u) for u in (endpoints or ())]
        ep_digest = hashlib.sha256("|".join(ep_list).encode("utf-8")).digest()
        sealed_name_bytes = _to_u8_bytes(sealed_name)
        secret_str = str(archive_secret or "")
        app_ex_hex = str(app_exclusive_key or "")
        app_exclusive_key = ""
        if ep_digest != _EXPECTED_EP_DIGEST or not sealed_name_bytes:
            _emit_output("\033[38;5;196m[!] Verification failed.\033[0m\n", tok)
            _emit_state("ERROR", "Integrity error", tok)
            return

        if vip_mode:
            archive_name_bytes = _unmask_layer3(5, sealed_name_bytes)
            expected_name_hash = _EXPECTED_VIP_ARCHIVE_NAME_HASH
        else:
            archive_name_bytes = _unmask_layer3(3, sealed_name_bytes)
            expected_name_hash = _EXPECTED_ARCHIVE_NAME_HASH

        if hashlib.sha256(archive_name_bytes).digest() != expected_name_hash:
            _emit_output("\033[38;5;196m[!] Verification failed.\033[0m\n", tok)
            _emit_state("ERROR", "Integrity error", tok)
            return

        try:
            status_code, payload = _fetch_and_unlock_in_memory(
                endpoints=ep_list,
                archive_name=archive_name_bytes.decode("utf-8"),
                archive_secret=secret_str,
                stop_evt=local_stop,
                app_exclusive_key=app_ex_hex,
            )
        finally:
            app_ex_hex = ""
            del app_ex_hex
            secret_str = ""
            del secret_str
        del archive_name_bytes

        if local_stop.is_set() or tok != _active_session_token or status_code == "STOP":
            _emit_state("STOPPED", "Stopped", tok)
            return

        if status_code == "UPDATE" and payload:
            _clear_ram_vfs()
            _emit_output("\033[38;5;214m[!] Update required.\033[0m\n", tok)
            _emit_update_required(payload, tok)
            _emit_state("STOPPED", "Update required", tok)
            return

        if status_code == "AUTH_ERROR":
            _clear_ram_vfs()
            _emit_output(
                "\033[38;5;196m[!] Archive key mismatch. Syncing updated vault key...\033[0m\n",
                tok,
            )
            _emit_state("ERROR", "Archive key mismatch", tok)
            return

        if status_code == "LANGUAGE_TAMPER":
            _clear_ram_vfs()
            _emit_output(
                "\033[38;5;196m[!] Foreign code or language tamper blocked.\033[0m\n",
                tok,
            )
            _emit_state("ERROR", "Integrity error", tok)
            return

        if status_code != "OK" or not isinstance(payload, dict):
            _clear_ram_vfs()
            _emit_output(
                "\033[38;5;196m[!] Connection failed. Check internet and tap START again.\033[0m\n",
                tok,
            )
            _emit_state("ERROR", "Connection error", tok)
            return

        ram_files = payload.get("files") or {}
        ram_dirs = payload.get("dirs") or set()
        payload = None

        _check_and_install_requirements_ram(ram_files, extra_pkgs_dir, local_stop, tok)
        if local_stop.is_set() or tok != _active_session_token:
            _clear_ram_vfs()
            _emit_state("STOPPED", "Stopped", tok)
            return

        entry_rel = _find_entry_rel_from_ram(ram_files)
        if not entry_rel or entry_rel not in ram_files:
            _clear_ram_vfs()
            _emit_output("\033[38;5;196m[!] Unable to launch.\033[0m\n", tok)
            _emit_state("ERROR", "Runtime missing", tok)
            return

        _install_ram_vfs(effective_state_dir, ram_files, ram_dirs, entry_rel)
        del ram_files
        del ram_dirs

        ws_real = os.path.realpath(effective_state_dir)
        virt_entry = os.path.join(ws_real, entry_rel.replace("/", os.sep))
        tmp_dir = os.path.join(ws_real, ".tmp")
        os.makedirs(tmp_dir, mode=0o700, exist_ok=True)
        _SESSION_ROOT_REAL = ws_real

        _register_sensitive_paths(
            workspace_dir,
            ws_real,
            tmp_dir,
            extra_pkgs_dir,
            effective_state_dir,
            os.path.dirname(ws_real),
        )

        os.environ["HOME"] = ws_real
        os.environ["PWD"] = ws_real
        os.environ["TMPDIR"] = tmp_dir
        os.environ["TEMP"] = tmp_dir
        os.environ["TMP"] = tmp_dir
        tempfile.tempdir = tmp_dir
        os.chdir(ws_real)
        importlib.invalidate_caches()
        _install_process_hooks(ws_real, extra_pkgs_dir, local_stop, tok)

        current_args = [virt_entry]
        if extra_args:
            for item in extra_args:
                if item:
                    current_args.append(str(item))

        session_loop = None
        try:
            session_loop = asyncio.new_event_loop()
            asyncio.set_event_loop(session_loop)
        except Exception:
            session_loop = None

        _install_io_hooks(local_stdin, local_stop, tok)
        _emit_state("RUNNING", "Running", tok)
        _emit_output("\033[38;5;46m[*] Ready.\033[0m\n\n", tok)

        entry_src = _RAM_FILES.get(entry_rel, b"").decode("utf-8", errors="replace")
        try:
            entry_code = compile(entry_src, virt_entry, "exec")
        except Exception as comp_exc:
            _emit_output(f"\n\033[38;5;196m[ERROR] {comp_exc}\033[0m\n", tok)
            _emit_state("ERROR", _sanitize_terminal_text(str(comp_exc)) or "Compile error", tok)
            return
        finally:
            del entry_src
            _RAM_FILES.pop(entry_rel, None)

        while not local_stop.is_set() and tok == _active_session_token:
            sys.argv = list(current_args)
            for p_dir in (extra_pkgs_dir, ws_real):
                if p_dir:
                    while p_dir in sys.path:
                        sys.path.remove(p_dir)
                    sys.path.insert(0, p_dir)
            os.chdir(ws_real)

            try:
                main_mod = types.ModuleType("__main__")
                main_mod.__file__ = virt_entry
                main_mod.__package__ = None
                main_mod.__cached__ = None
                main_mod.__builtins__ = builtins
                prev_main = sys.modules.get("__main__")
                sys.modules["__main__"] = main_mod
                try:
                    exec(entry_code, main_mod.__dict__)
                finally:
                    if prev_main is not None:
                        sys.modules["__main__"] = prev_main
                _emit_output("\n\033[38;5;51m[*] Session finished.\033[0m\n", tok)
                _emit_state("STOPPED", "Finished", tok)
                break
            except _RestartSignal as restart:
                next_args = [virt_entry]
                for a in restart.args[1:]:
                    if a != virt_entry and not str(a).endswith(".py"):
                        next_args.append(str(a))
                current_args = next_args
                _emit_output("\n\033[38;5;214m[↻] Restarting...\033[0m\n", tok)
                continue
            except SystemExit as exit_exc:
                code = exit_exc.code
                _emit_output(f"\n\033[38;5;214m[*] Ended (code={code}).\033[0m\n", tok)
                _emit_state("STOPPED", "Stopped", tok)
                break
            except KeyboardInterrupt:
                _emit_output("\n\033[38;5;214m[!] Stopped.\033[0m\n", tok)
                _emit_state("STOPPED", "Stopped", tok)
                break
            except Exception as exc:
                _emit_output(f"\n\033[38;5;196m[ERROR] {exc}\033[0m\n", tok)
                _emit_output(f"\033[38;5;245m{traceback.format_exc()}\033[0m\n", tok)
                _emit_state("ERROR", _sanitize_terminal_text(str(exc)) or "Runtime error", tok)
                break
    finally:
        try:
            asyncio.set_event_loop(None)
            if "session_loop" in locals() and session_loop is not None and not session_loop.is_closed():
                session_loop.close()
        except Exception:
            pass
        with _runner_lock:
            is_owner = (_active_session_token == tok)
            if is_owner:
                _runner_thread = None
        if is_owner:
            _SESSION_ROOT_REAL = ""
            tempfile.tempdir = _orig_tempfile_dir
            for env_k, orig_v in (
                ("HOME", _orig_env_home),
                ("PWD", _orig_env_pwd),
                ("TMPDIR", _orig_env_tmpdir),
                ("TEMP", _orig_env_temp),
                ("TMP", _orig_env_tmp),
            ):
                if orig_v is None:
                    os.environ.pop(env_k, None)
                else:
                    os.environ[env_k] = orig_v
            _restore_io_hooks()
            _clear_ram_vfs()


def run_shell_command(workspace_dir: str, command: str, callback) -> str:
    global _callback_ref
    with _runner_lock:
        if _runner_thread is not None and _runner_thread.is_alive():
            return "BUSY"
        _callback_ref = callback
        tok = _active_session_token
    _configure_ssl()
    os.makedirs(workspace_dir, exist_ok=True)
    os.chdir(workspace_dir)

    cmd = (command or "").strip()
    if not cmd:
        return ""

    if cmd in ("clear", "cls"):
        if callback is not None:
            callback.onOutput("\x1b[2J\x1b[H", tok)
        return "CLEARED"

    if cmd == "help":
        if callback is not None:
            callback.onOutput("\033[38;5;51mTap START to begin, then enter commands here.\033[0m\n", tok)
        return "OK"

    if callback is not None:
        callback.onOutput("\033[38;5;214m[!] Press START first to send commands.\033[0m\n", tok)
    return "OK"


def validate_python_syntax(source_text: str) -> str:
    try:
        raw = (source_text or "").encode("utf-8", errors="strict")
        stripped = raw.lstrip(b"\xef\xbb\xbf \t\r\n")
        lower_head = stripped[:64].lower()
        for hdr in _FOREIGN_SCRIPT_HEADERS:
            if stripped.startswith(hdr) or lower_head.startswith(hdr.lower()):
                return "Foreign or non-Python script header blocked"
        compile(source_text or "", "<admin_script>", "exec")
        return "OK"
    except SyntaxError as exc:
        line_no = exc.lineno or 1
        msg = exc.msg or "invalid syntax"
        return f"Syntax error on line {line_no}: {msg}"
    except Exception as exc:
        return str(exc) or "Invalid Python code"
