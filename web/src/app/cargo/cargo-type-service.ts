import { ApiService } from 'src/app/commons/api.service';
import { Injectable } from '@angular/core';
import { map, Observable } from 'rxjs';
import { CargoTypeDTO, CargoTypesResponseDTO } from 'src/app/cargo/cargo';

@Injectable({
  providedIn: 'root',
})
export class CargoTypeService extends ApiService {
  private readonly endpoint = `${this.apiUrl}/cargo-types`;

  getAll(): Observable<CargoTypeDTO[]> {
    return this.http
      .get<CargoTypesResponseDTO>(`${this.endpoint}/all`)
      .pipe(map((response) => response.items));
  }
}
