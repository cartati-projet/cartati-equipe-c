/** Raccourcit un identifiant long (UUID) pour l'affichage : les 8 premiers caractères suivis de « … ». */
export function shortId(id: string | null | undefined): string {
  if (!id) {
    return '—';
  }
  return id.length > 8 ? `${id.slice(0, 8)}…` : id;
}
