/** Datum als yyyy-MM-dd in de lokale tijdzone (geen UTC-verschuiving zoals bij toISOString). */
export function isoDate(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/** De vorige kalendermaand. */
export function lastMonth(today: Date = new Date()): { from: string; until: string } {
  const first = new Date(today.getFullYear(), today.getMonth() - 1, 1);
  const last = new Date(today.getFullYear(), today.getMonth(), 0);
  return { from: isoDate(first), until: isoDate(last) };
}
