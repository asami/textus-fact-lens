#!/bin/sh
set -eu
demo_revoked=
demo_saved_phase=
case "${1-}" in
  --correction-while-revoked)
    demo_revoked=correct-while-revoked
    shift
    ;;
  --recorrect-after-restoration)
    demo_revoked=correct-while-revoked-before-recorrection
    shift
    ;;
  --restore-recorrected)
    demo_saved_phase=restore-recorrected
    shift
    ;;
  --restore-public-bibliography)
    demo_saved_phase=restore-public-bibliography
    shift
    ;;
  --restart-with-public-bibliography)
    demo_saved_phase=restart-with-public-bibliography
    shift
    ;;
  --revoke-colophon-with-public-bibliography)
    demo_saved_phase=revoke-colophon-with-public-bibliography
    shift
    ;;
esac
if [ "$#" -ne 11 ]; then
  echo "Usage: $0 [--correction-while-revoked|--recorrect-after-restoration|--restore-recorrected|--restore-public-bibliography|--restart-with-public-bibliography|--revoke-colophon-with-public-bibliography] work-dir java runtime-classpath-file test-classes fact-lens.car bok.car sie.car scraper.car workbench.car lake.car drools-provider.car" >&2
  exit 2
fi
demo_work=$1
demo_java=$2
demo_runtime=$(cat "$3")
demo_classes=$4
shift 4
mkdir "$demo_work/home"
demo_classpath="$demo_classes:$demo_runtime"
if [ -n "$demo_saved_phase" ]; then
  exec "$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo "$demo_saved_phase" "$demo_work" "$@"
fi
if [ -n "$demo_revoked" ]; then
  "$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo "$demo_revoked" "$demo_work" "$@"
  exec "$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo restore-revoked-correction "$demo_work" "$@"
fi
"$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo withdraw "$demo_work" "$@"
"$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo restore-withdrawal "$demo_work" "$@"
exec "$demo_java" -Duser.home="$demo_work/home" -cp "$demo_classpath" DroolsVisibilityRestartDemo restore-correction "$demo_work" "$@"
