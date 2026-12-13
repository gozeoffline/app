#!/bin/sh
# Turns on the repository's Git hooks for this clone. Undo: git config --unset core.hooksPath
set -e
cd "$(git rev-parse --show-toplevel)"
chmod +x .githooks/* 2>/dev/null || true
git config core.hooksPath .githooks
echo "Hooks enabled from .githooks/. Scanners: python scripts/install-tools.py"
