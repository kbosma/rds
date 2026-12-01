import { Injectable, inject } from '@angular/core';
import { ApiService } from '../../core/services/api.service';
import { Accommodation, UnlistedAccommodation } from '../../shared/models';

@Injectable({ providedIn: 'root' })
export class AccommodationService {
  private api = inject(ApiService);
  private readonly endpoint = 'accommodations';

  getAll() {
    return this.api.getAll<Accommodation>(this.endpoint);
  }

  getById(id: string) {
    return this.api.getById<Accommodation>(this.endpoint, id);
  }

  create(accommodation: Partial<Accommodation>) {
    return this.api.create<Accommodation>(this.endpoint, accommodation);
  }

  update(id: string, accommodation: Partial<Accommodation>) {
    return this.api.update<Accommodation>(this.endpoint, id, accommodation);
  }

  /** Een losse accommodatie voor één boeking (met adressen); staat niet in de lijst. */
  createUnlisted(accommodation: UnlistedAccommodation) {
    return this.api.create<Accommodation>(`${this.endpoint}/unlisted`, accommodation as Partial<Accommodation>);
  }

  /** Een losse accommodatie opnemen in de lijst; een code is dan verplicht. */
  addToList(id: string, key: string) {
    return this.api.update<Accommodation>(this.endpoint, `${id}/listed`, { key });
  }

  delete(id: string) {
    return this.api.delete(this.endpoint, id);
  }
}
