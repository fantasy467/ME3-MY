#!/usr/bin/env bash
set -uo pipefail
cd "$(dirname "$0")/.."
FAIL=0
fail() { echo "FAIL: $1"; FAIL=1; }
ok() { echo "OK  : $1"; }

if grep -rE "material-icons-extended|material-icons" --include="*.kts" --include="*.gradle" . >/dev/null 2>&1; then
  fail "出现 material-icons-extended"; grep -rnE "material-icons" --include="*.kts" --include="*.gradle" .
else
  ok "无 material-icons-extended"
fi

if grep -rnE "SegmentedButton|NavigationDrawer" app/src/main/java >/dev/null 2>&1; then
  fail "出现 SegmentedButton / NavigationDrawer"; grep -rnE "SegmentedButton|NavigationDrawer" app/src/main/java
else
  ok "无 SegmentedButton / NavigationDrawer"
fi

if grep -rnE "androidx\.compose\.ui\.graphics\.Path|drawPath\(|Path\(" app/src/main/java >/dev/null 2>&1; then
  fail "出现手绘 Path"; grep -rnE "androidx\.compose\.ui\.graphics\.Path|drawPath\(|Path\(" app/src/main/java
else
  ok "无手绘 Icon Path"
fi

if grep -rnE "Color\(0x|Color\.parseColor|#[0-9A-Fa-f]{6}" app/src/main/java >/dev/null 2>&1; then
  fail "Kotlin 出现硬编码颜色"; grep -rnE "Color\(0x|Color\.parseColor|#[0-9A-Fa-f]{6}" app/src/main/java
else
  ok "Kotlin 无硬编码 hex 颜色"
fi

if grep -rnE "CircularProgressIndicator|Toast\.makeText|OutlinedTextField" app/src/main/java >/dev/null 2>&1; then
  fail "出现被禁止的旧组件"; grep -rnE "CircularProgressIndicator|Toast\.makeText|OutlinedTextField" app/src/main/java
else
  ok "无旧组件 (CircularProgressIndicator / Toast / OutlinedTextField)"
fi

if grep -nE "androidx\.compose\.material[^3]" app/build.gradle.kts >/dev/null 2>&1; then
  fail "存在 material3 之外的 compose material 依赖"
else
  ok "仅引入 material3（无其他 material 依赖）"
fi

if grep -nE "material3:1\.5\.0" app/build.gradle.kts >/dev/null 2>&1; then
  ok "material3 版本为 1.5.0"
else
  fail "material3 版本不是 1.5.0"
fi

exit $FAIL
