export interface Supplier {
  supplierId: string;
  /** Leeg bij een losse leverancier. */
  key: string | null;
  name: string;
  telephone?: string | null;
  /** false = losse leverancier, alleen aangemaakt vanuit een inkooppost. */
  listed?: boolean;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}
