#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
fetch() {
    local dest=$1 repo=$2 rev=$3 digest=$4
    if [[ -f "$dest/.revision" && "$(cat "$dest/.revision")" = "$rev" ]]; then return; fi
    mkdir -p "$dest"
    local archive="$dest/source.tar.gz"
    curl --retry 2 -fsSL "https://codeload.github.com/$repo/tar.gz/$rev" -o "$archive"
    echo "$digest  $archive" | sha256sum -c -
    tar -xzf "$archive" -C "$dest" --strip-components=1
    echo "$rev" > "$dest/.revision"
}
fetch build/paintsrc leejet/stable-diffusion.cpp 5900ef6605c6fbf7934239f795c13c97bc993853 e29cdd30c65b1d7d19d0cbf7b1c2d792634675493cac005ee843c18b56c1ce6d
fetch build/paintsrc/ggml ggml-org/ggml 7dee1d6a1e7611f238d09be96738388da97c88ed 86d6ff1b056d4186392e62480acbeea06944a18e6bcbef333b1a1c54134dfb9b
