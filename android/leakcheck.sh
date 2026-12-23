#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

if git rev-parse --git-dir >/dev/null 2>&1; then
    mapfile -t FILES < <(git ls-files --cached --others --exclude-standard)
else
    mapfile -t FILES < <(find . -type f -not -path './.git/*' -not -path '*/build/*' -not -path '*/.gradle/*' -not -path '*/.kotlin/*' -not -path '*/signing/*' -not -path '*/dist/*' -not -name local.properties | sed 's|^\./||')
fi

FAIL=0
fail() { echo "leakcheck: $*" >&2; FAIL=1; }

for f in "${FILES[@]}"; do
    case "$f" in
        *.keystore|*.jks|*.p12|*.pem|*.key|signing/*|*/signing/*|local.properties|*/local.properties|*signing.properties|*.apk|*.aab)
            fail "$f must not be committed" ;;
    esac
done

TEXT=()
for f in "${FILES[@]}"; do
    case "$f" in
        *.kt|*.kts|*.xml|*.md|*.sh|*.properties|*.pro|*.txt|*.gitignore) [ -f "$f" ] && TEXT+=("$f") ;;
    esac
done
[ "${#TEXT[@]}" -gt 0 ] || { echo "leakcheck: no files to scan" >&2; exit 1; }

hits=$(grep -nE -- '-----BEGIN [A-Z ]*PRIVATE KEY-----|(store|key)Password *= *"[^"]+"|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{30,}|xox[abp]-[0-9A-Za-z-]{10,}' "${TEXT[@]}" || true)
[ -z "$hits" ] || fail "possible secret:
$hits"

hits=$(grep -noE '[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}' "${TEXT[@]}" | grep -vE 'users\.noreply\.github\.com|@example\.(com|org)|@string/|@drawable/|@array/|@xml/|@layout/|@id/|@style/|@color/|@mipmap/|@android:|@\+id/' || true)
[ -z "$hits" ] || fail "email address found:
$hits"

hits=$(grep -nE '/mnt/project-files|/home/[a-z]+/|C:\\Users\\' "${TEXT[@]}" | grep -v '^android/leakcheck.sh:' || true)
[ -z "$hits" ] || fail "machine-specific path found:
$hits"

KT=()
for f in "${TEXT[@]}"; do case "$f" in *.kt|*.kts) KT+=("$f") ;; esac; done
hits=$(grep -nE '^\s*(//|/\*|\*/|\* )' "${KT[@]}" || true)
[ -z "$hits" ] || fail "comment found (the project keeps code free of comments):
$hits"

[ "$FAIL" = 0 ] && echo "leakcheck: ok (${#FILES[@]} files)"
exit "$FAIL"
