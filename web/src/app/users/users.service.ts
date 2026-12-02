import { Injectable } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ApiService } from 'src/app/commons/api.service';
import { UsersSearchResponse } from './users';

@Injectable({ providedIn: 'root' })
export class UsersService extends ApiService {
  private readonly endpoint = `${this.apiUrl}/users`;

  searchUsers(
    page: number,
    size: number
  ): Observable<UsersSearchResponse> {
    const params = new HttpParams()
      .set('page', page)
      .set('size', size);

    return this.http.get<UsersSearchResponse>(
      `${this.endpoint}/search`,
      { params }
    );
  }

  setBlocked(
    id: string,
    isBlocked: boolean
  ): Observable<void> {
    return this.http.patch<void>(
      `${this.endpoint}/${encodeURIComponent(id)}/block`,
      { isBlocked }
    );
  }
}
