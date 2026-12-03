import { Injectable, inject } from '@angular/core';
import { ApiService } from '../../core/services/api.service';
import { Supplier } from '../../shared/models';

@Injectable({ providedIn: 'root' })
export class SupplierService {
  private api = inject(ApiService);
  private readonly endpoint = 'suppliers';

  getAll() {
    return this.api.getAll<Supplier>(this.endpoint);
  }

  getById(id: string) {
    return this.api.getById<Supplier>(this.endpoint, id);
  }

  create(supplier: Partial<Supplier>) {
    return this.api.create<Supplier>(this.endpoint, supplier);
  }

  update(id: string, supplier: Partial<Supplier>) {
    return this.api.update<Supplier>(this.endpoint, id, supplier);
  }

  /** Neemt een losse leverancier (aangemaakt vanuit een inkooppost) op in de lijst; een code is dan verplicht. */
  addToList(id: string, key: string) {
    return this.api.update<Supplier>(this.endpoint, `${id}/listed`, { key });
  }

  delete(id: string) {
    return this.api.delete(this.endpoint, id);
  }
}
