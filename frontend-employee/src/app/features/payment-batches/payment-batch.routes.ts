import { Routes } from '@angular/router';

export const paymentBatchRoutes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./payment-batch-list.component').then((m) => m.PaymentBatchListComponent),
  },
  {
    path: ':id',
    loadComponent: () =>
      import('./payment-batch-detail.component').then((m) => m.PaymentBatchDetailComponent),
  },
];
