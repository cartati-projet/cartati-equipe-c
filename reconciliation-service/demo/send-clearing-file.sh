#!/usr/bin/env bash
# Démonstration : joue le rôle du switch (équipe B) et envoie un fichier de compensation à reconciliation-service.
# Le fichier est construit à partir du journal RÉEL de l'émetteur, puis on y introduit des écarts à la demande.
#
# Usage : INTERNAL_API_TOKEN=... ./send-clearing-file.sh 2026-12-14 [--drop-one] [--add-fake] [--wrong-amount]
#   --drop-one      retire une ligne du fichier  -> écart MISSING_IN_CLEARING (la banque a débité, pas le switch)
#   --add-fake      ajoute une ligne inconnue    -> écart MISSING_AT_ISSUER   (le switch a compensé, pas la banque)
#   --wrong-amount  change un montant            -> écart AMOUNT_MISMATCH
# Variables : ISSUER_URL (défaut http://localhost:8084), RECON_URL (défaut http://localhost:8087)
set -euo pipefail
: "${INTERNAL_API_TOKEN:?INTERNAL_API_TOKEN doit être défini}"
DATE="${1:?date au format AAAA-MM-JJ}"; shift || true
ISSUER_URL="${ISSUER_URL:-http://localhost:8084}"
RECON_URL="${RECON_URL:-http://localhost:8087}"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT

curl -fsS -H "X-Internal-Token: $INTERNAL_API_TOKEN" "$ISSUER_URL/internal/ledger?date=$DATE&size=500" > "$TMP/ledger.json"

jq -r '.items[] | [.transactionId, (.authorizationCode // ""), .type, .amountCents, .currency, .cardMasked,
        .merchantId, .status, .occurredAt] | @csv' "$TMP/ledger.json" | tr -d '"' > "$TMP/rows.csv"

for opt in "$@"; do
  case "$opt" in
    --drop-one)     sed -i '1d' "$TMP/rows.csv" ;;
    --add-fake)     echo "$(cat /proc/sys/kernel/random/uuid),FAKE01,CAPTURE,9900,MAD,411111******1111,$(cat /proc/sys/kernel/random/uuid),CAPTUREE,${DATE}T12:00:00Z" >> "$TMP/rows.csv" ;;
    --wrong-amount) awk -F, 'NR==1{$4=$4+100} {print}' OFS=, "$TMP/rows.csv" > "$TMP/rows2.csv" && mv "$TMP/rows2.csv" "$TMP/rows.csv" ;;
    *) echo "Option inconnue : $opt" >&2; exit 1 ;;
  esac
done

{ echo "transactionId,authorizationCode,type,amountCents,currency,cardMasked,merchantId,status,occurredAt"; cat "$TMP/rows.csv"; } > "$TMP/clearing.csv"
COUNT=$(grep -c . "$TMP/rows.csv" || true)
CAPTURES=$(awk -F, '$3=="CAPTURE"{s+=$4} END{print s+0}' "$TMP/rows.csv")
REFUNDS=$(awk -F, '$3=="REFUND"{s+=$4} END{print s+0}' "$TMP/rows.csv")
SHA=$(sha256sum "$TMP/clearing.csv" | cut -d' ' -f1)
BATCH=$(cat /proc/sys/kernel/random/uuid)
cat > "$TMP/metadata.json" <<JSON
{"batchId":"$BATCH","businessDate":"$DATE","itemCount":$COUNT,"captureTotalCents":$CAPTURES,"refundTotalCents":$REFUNDS,
 "sha256":"$SHA","generatedAt":"$(date -u +%Y-%m-%dT%H:%M:%SZ)"}
JSON

echo "Envoi du lot $BATCH ($COUNT lignes)..."
curl -fsS -X POST "$RECON_URL/internal/clearing-files" -H "X-Internal-Token: $INTERNAL_API_TOKEN" \
  -F "metadata=@$TMP/metadata.json;type=application/json" -F "file=@$TMP/clearing.csv;type=text/csv"
echo
echo "Résultat : GET $RECON_URL/internal/clearing-files/$BATCH  puis, avec un JWT agent, /api/reconciliation/batches/$BATCH"
