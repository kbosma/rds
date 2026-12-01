/**
 * Diëten en allergieën/intoleranties uit de vaste lijst (backend: DietaryRequirement). De waarde gaat over de API;
 * het label staat in i18n onder `dietary.<waarde>`. Een allergie kan gevaarlijk zijn en staat apart.
 */
export const DIETS = ['vegetarisch', 'veganistisch', 'pescotarisch', 'halal', 'koosjer'] as const;

export const ALLERGIES = [
  'gluten', 'lactose', 'noten', 'pinda', 'schaaldieren', 'weekdieren', 'vis', 'ei',
  'soja', 'selderij', 'mosterd', 'sesam', 'sulfiet', 'lupine',
] as const;

/** Maximale lengte van de toelichting (backend: @Size(max = 500)). */
export const DIETARY_NOTES_MAX = 500;

/** De keuzes van één groep, in de volgorde van de vaste lijst. */
export function dietaryOfCategory(values: readonly string[] | null | undefined, category: 'diet' | 'allergy'): string[] {
  const list: readonly string[] = category === 'allergy' ? ALLERGIES : DIETS;
  const chosen = new Set(values ?? []);
  return list.filter((v) => chosen.has(v));
}
