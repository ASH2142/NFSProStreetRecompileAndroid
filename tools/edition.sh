# Sourced by the build scripts. PS_EDITION selects the game version:
#   ru  Media ID 711A72AA, Russian, TU2 0.0.2.16 (default)
#   us  Media ID 23801945, English, TU2 0.0.2.11
case "${PS_EDITION:=ru}" in
  ru) media=711A72AA; xex=c9bb23b0a26205321f2b060da59d051d657924373f7d4e9118708ca31a361e4b ;;
  us) media=23801945; xex=73773362d1e43416e6e00c1a1358fd719c18828474152bfd18fa83fac786be62 ;;
  *) echo "Unknown PS_EDITION: $PS_EDITION" >&2; exit 2 ;;
esac
export PS_EDITION
base=private/$media
generated=$base/generated/$PS_EDITION
objects_dir=build/$PS_EDITION-android
