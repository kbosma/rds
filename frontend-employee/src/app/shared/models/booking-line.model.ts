export interface BookingLine {
  bookingLineId: string;
  bookingId: string;
  accommodationId: string;
  /** Leeg bij een losse accommodatie zonder leverancier. */
  supplierId: string | null;
  accommodationName: string;
  supplierName: string | null;
  /** Staat de accommodatie van deze regel in de lijst? (false = losse accommodatie) */
  accommodationListed?: boolean;
  fromDate: string;
  untilDate: string;
  price: number;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}
