/**
 * Diëten en allergieën/intoleranties uit de vaste lijst (backend: DietaryRequirement, migratie V29). De waarde is de
 * tekst die over de API gaat; het label staat in i18n onder `dietary.<waarde>`. Een dieet is een voorkeur, een
 * allergie of intolerantie kan gevaarlijk zijn: die tonen we apart en in een waarschuwingskleur.
 */
export type DietaryCategory = 'diet' | 'allergy';

export const DIETS = ['vegetarisch', 'veganistisch', 'pescotarisch', 'halal', 'koosjer'] as const;

export const ALLERGIES = [
  'gluten', 'lactose', 'noten', 'pinda', 'schaaldieren', 'weekdieren', 'vis', 'ei',
  'soja', 'selderij', 'mosterd', 'sesam', 'sulfiet', 'lupine',
] as const;

/** Maximale lengte van de vrije toelichting (backend: @Size(max = 500)). */
export const DIETARY_NOTES_MAX = 500;

export function dietaryCategory(value: string): DietaryCategory {
  return (ALLERGIES as readonly string[]).includes(value) ? 'allergy' : 'diet';
}

/** De keuzes van één groep, in de volgorde van de vaste lijst. */
export function dietaryOfCategory(values: readonly string[] | null | undefined, category: DietaryCategory): string[] {
  const list: readonly string[] = category === 'allergy' ? ALLERGIES : DIETS;
  const chosen = new Set(values ?? []);
  return list.filter((v) => chosen.has(v));
}
