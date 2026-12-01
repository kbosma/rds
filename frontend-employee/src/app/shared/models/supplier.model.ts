export interface Supplier {
  supplierId: string;
  key: string;
  name: string;
  telephone?: string | null;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}
