from __future__ import annotations

import argparse
import os
from pathlib import Path

from .http import create_server


def main() -> None:
    parser = argparse.ArgumentParser(description="Run the AgentShelf local API")
    parser.add_argument("--host", default=os.environ.get("AGENTSHELF_HOST", "127.0.0.1"))
    parser.add_argument("--port", type=int, default=int(os.environ.get("AGENTSHELF_PORT", "8787")))
    parser.add_argument("--data", type=Path, default=Path(os.environ.get("AGENTSHELF_DATA", "backend/data")))
    parser.add_argument("--quiet", action="store_true")
    parser.add_argument("--seed-dev", action="store_true",
                        default=os.environ.get("AGENTSHELF_SEED_DEV") == "1",
                        help="seed local development owners and publisher tokens")
    args = parser.parse_args()
    server = create_server(args.host, args.port, args.data, args.quiet, args.seed_dev)
    print(f"AgentShelf API listening on http://{args.host}:{args.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
