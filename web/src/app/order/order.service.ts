import { Injectable } from '@angular/core';
import { ApiService } from 'src/app/commons/api.service';
import { Observable } from 'rxjs';
import {
  OrderCalculateRequestDTO,
  OrderCalculateResponseDTO,
  OrderCreateRequestDTO,
  OrderCreateResponseDTO,
  OrderDetailResponseDTO,
  OrderOverviewResponseDTO
} from 'src/app/order/order';
import { HttpParams } from '@angular/common/http';
import { includeHeaders } from 'src/app/commons/include-header';

export type ApiIncludes =
  'trainSet' |
  'cargoType' |
  'station' |
  'wagon' |
  'user' |
  'railwayNode'

export interface OrderPageRequest {
  pageNumber: number
  pageSize: number
  userId?: string
  includes?: ApiIncludes[]
}

@Injectable({
  providedIn: 'root'
})
export class OrdersService extends ApiService {
  private readonly endpoint = `${this.apiUrl}/orders`

  private readonly overviewIncludes: ApiIncludes[] = [
    'trainSet',
    'cargoType',
    'station'
  ]

  searchOrders(request: OrderPageRequest): Observable<OrderOverviewResponseDTO> {

    let params = new HttpParams()
      .set('page', request.pageNumber)
      .set('size', request.pageSize)

    if (request.userId) {
      params = params.set('userId', request.userId)
    }

    const includes = request.includes ?? this.overviewIncludes

    return this.http.get<OrderOverviewResponseDTO>(`${this.endpoint}/search`, {
      params,
      headers: includeHeaders(includes)
    })
  }

  getOrderDetail(
    id: string,
    includes: ApiIncludes[] =
    ['trainSet', 'cargoType', 'station', 'wagon']
  ): Observable<OrderDetailResponseDTO> {
    return this.http.get<OrderDetailResponseDTO>(
      `${this.endpoint}/${id}`,
      {headers: includeHeaders(includes)}
    )
  }

  cancelOrder(id: string): Observable<void> {
    return this.http.post<void>(
      `${this.endpoint}/${id}/cancel`,
      null
    );
  }

  calculateOrder(
    payload: OrderCalculateRequestDTO,
    includes: ApiIncludes[] = ['railwayNode'],
  ): Observable<OrderCalculateResponseDTO> {
    return this.http.post<OrderCalculateResponseDTO>(
      `${this.endpoint}/calculate`,
      payload,
      { headers: includeHeaders(includes) },
    );
  }

  createOrder(payload: OrderCreateRequestDTO): Observable<OrderCreateResponseDTO> {
    return this.http.post<OrderCreateResponseDTO>(this.endpoint, payload);
  }

  updateOrder(
    id: string,
    payload: OrderCreateRequestDTO
  ): Observable<OrderDetailResponseDTO> {
    return this.http.put<OrderDetailResponseDTO>(
      `${this.endpoint}/${id}`,
      payload
    );
  }
}
