#!/usr/bin/env bash
# Сборка lista-binaries.zip из частей part-00..part-NN
# Использование: bash assemble.sh [каталог-с-частями]
set -euo pipefail

DIR="${1:-.}"
cd "$DIR"

PARTS=(lista-binaries.zip.part-*)
if [ ! -e "${PARTS[0]}" ]; then
  echo "ОШИБКА: не найдены части lista-binaries.zip.part-* в $DIR" >&2
  exit 1
fi

echo "Собираю из ${#PARTS[@]} частей..."
cat lista-binaries.zip.part-* > lista-binaries.zip

echo "Проверяю SHA-256..."
if command -v sha256sum >/dev/null 2>&1; then
  EXPECTED=$(grep 'lista-binaries.zip$' SHA256SUMS 2>/dev/null | awk '{print $1}') || true
  if [ -n "${EXPECTED:-}" ]; then
    ACTUAL=$(sha256sum lista-binaries.zip | awk '{print $1}')
    if [ "$ACTUAL" = "$EXPECTED" ]; then
      echo "OK: SHA-256 совпадает ($ACTUAL)"
    else
      echo "ОШИБКА: SHA-256 не совпадает! ожидался $EXPECTED, получен $ACTUAL" >&2
      exit 1
    fi
  else
    echo "SHA256SUMS не найден рядом — пропускаю проверку хеша"
  fi
fi

echo "Распаковываю в ./binaries ..."
unzip -o -q lista-binaries.zip
echo "Готово. Содержимое:"
ls -la binaries/
