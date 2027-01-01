#!/usr/bin/env bash
# Shell for the workflows: when a step fails, its last lines become the error note on the page of the run. loud.sh <script>
set -o pipefail; bash -eo pipefail "$1" 2>&1 | tee /tmp/said.txt; c=${PIPESTATUS[0]}
[ "$c" = 0 ] || { t=$(tr '\r' '\n' < /tmp/said.txt | sed 's/\x1b\[[0-9;]*m//g' | grep -v '^\s*$' | tail -${LINES_TOLD:-28} | cut -c1-260 | tail -c 3600 | sed 's/%/%25/g' | sed ':a;N;$!ba;s/\n/%0A/g'); echo "::error::$t"; }
exit "$c"
