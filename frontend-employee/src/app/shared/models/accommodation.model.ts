import { Address } from './address.model';

export interface Accommodation {
  accommodationId: string;
  /** Code; verplicht in de lijst, optioneel voor een losse accommodatie. */
  key: string | null;
  name: string;
  /** In de lijst Accommodaties (true) of een losse accommodatie voor één boeking (false). */
  listed?: boolean;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}

/** Een losse accommodatie voor één boeking: naam verplicht, code optioneel, met adressen. */
export interface UnlistedAccommodation {
  key: string | null;
  name: string;
  addresses: Partial<Address>[];
}
