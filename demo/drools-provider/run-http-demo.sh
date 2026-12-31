#!/bin/sh
set -eu
if [ "$#" -lt 11 ] || [ "$#" -gt 12 ]; then
  echo "Usage: $0 work-dir java runtime-classpath-file test-classes fact-lens.car bok.car sie.car scraper.car workbench.car lake.car drools-provider.car [--support-changes|--reader-visibility|--revoke-colophon-access|--restore-colophon-access|--correct-colophon-while-revoked]" >&2
  exit 2
fi
demo_work=$1
demo_java=$2
demo_runtime=$(cat "$3")
demo_classes=$4
shift 4
mkdir "$demo_work/home"
exec "$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classes:$demo_runtime" DroolsProviderDemo "$demo_work" "$@"
