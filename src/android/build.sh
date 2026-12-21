#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
FRAME=1 LAB_PROBE=1 bash lab/build.sh
