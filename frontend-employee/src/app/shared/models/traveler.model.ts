export interface Traveler {
  travelerId: string;
  bookingId: string;
  firstname: string;
  prefix: string;
  lastname: string;
  gender: string;
  birthdate: string;
  initials: string;
  /** Keuzes uit de vaste lijst (zie dietary.model.ts), bv. ['vegetarisch', 'noten']. */
  dietaryRequirements?: string[];
  dietaryNotes?: string | null;
  /** Alleen-lezen: wanneer en door wie ('employee' | 'booker') de dieetwensen het laatst wijzigden. */
  dietaryModifiedAt?: string | null;
  dietaryModifiedBy?: 'employee' | 'booker' | null;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}
