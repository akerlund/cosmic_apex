"""Writes a file so that it is either the complete new content or left exactly as it was: never a half-written file."""
import os, tempfile


def write_atomic(path, data):
    """Writes [data] (bytes, or str as UTF-8) to [path] through a temporary file in the same directory and an atomic rename."""
    if isinstance(data, str):
        data = data.encode("utf-8")
    path = os.path.abspath(path)
    d = os.path.dirname(path)
    os.makedirs(d, exist_ok=True)
    fd, tmp = tempfile.mkstemp(prefix="." + os.path.basename(path) + ".", suffix=".tmp", dir=d)
    try:
        # mkstemp makes the file private (0600); give it the mode an ordinary open() would have
        umask = os.umask(0); os.umask(umask)
        os.chmod(tmp, 0o666 & ~umask)
        with os.fdopen(fd, "wb") as f:
            f.write(data)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp, path)
    except BaseException:
        try:
            os.unlink(tmp)
        except FileNotFoundError:
            pass
        raise
