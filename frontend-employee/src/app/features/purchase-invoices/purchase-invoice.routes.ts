import { Routes } from '@angular/router';
import { authorityGuard } from '../../core/auth/authority.guard';
import { ACCESS } from '../../core/auth/access';

export const purchaseInvoiceRoutes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./purchase-invoice-list.component').then((m) => m.PurchaseInvoiceListComponent),
  },
  {
    path: 'new',
    canActivate: [authorityGuard],
    data: { access: ACCESS.purchaseInvoiceCreate },
    loadComponent: () =>
      import('./purchase-invoice-editor.component').then((m) => m.PurchaseInvoiceEditorComponent),
  },
  {
    path: ':id',
    loadComponent: () =>
      import('./purchase-invoice-editor.component').then((m) => m.PurchaseInvoiceEditorComponent),
  },
];
