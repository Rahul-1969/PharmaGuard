#!/bin/bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
export PATH="${SCRIPT_DIR}/../bin:${PATH}"
cd "${SCRIPT_DIR}"

# Chaincode upgrade script for an existing pharmaguard-channel deployment.
# Assumes an already-running network where earlier sequence(s) (e.g. v1.0 seq 1 / v1.1 seq 2)
# are committed. For initial deployment on a fresh channel, run:
#   ./network.sh deployCC -c pharmaguard-channel -ccn pharmaguard -ccp ../../chaincode/pharmaguard-contract -ccl java -ccv 1.0 -ccs 1
CC_VERSION="${CC_VERSION:-1.2}"
CC_SEQUENCE="${CC_SEQUENCE:-3}"
./network.sh deployCC -c pharmaguard-channel -ccn pharmaguard -ccp ../../chaincode/pharmaguard-contract -ccl java -ccv "${CC_VERSION}" -ccs "${CC_SEQUENCE}"
