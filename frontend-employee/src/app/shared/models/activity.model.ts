export interface Activity {
  activityId: string;
  name: string;
  description: string;
  activityType: string;
  /** In de lijst Activiteiten (true) of een losse activiteit voor één boeking (false). */
  listed?: boolean;
  createdAt: string;
  createdBy: string;
  modifiedAt: string;
  modifiedBy: string;
  tenantOrganization: string;
}
