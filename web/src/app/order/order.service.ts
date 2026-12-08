import {Injectable} from '@angular/core'
import {ApiService} from 'src/app/commons/api.service'
import {Observable, retry} from 'rxjs'
import {
  OrderOverviewResponseDTO,
  OrderDetailResponseDTO, OrderCalculateRequestDTO, OrderCalculateResponseDTO, OrderCreateRequestDTO,
  OrderCreateResponseDTO
} from 'src/app/order/order';
import {HttpHeaders, HttpParams} from '@angular/common/http'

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

    let headers = new HttpHeaders()

    if (includes.length > 0) {
      headers = headers.set('X-Include', includes.join(','))
    }

    return this.http.get<OrderOverviewResponseDTO>(`${this.endpoint}/search`, {
      params,
      headers
    }).pipe(
      retry(1)
    )
  }

  getOrderDetail(
    id: string,
    includes: ApiIncludes[] =
    ['trainSet', 'cargoType', 'station', 'wagon']
  ): Observable<OrderDetailResponseDTO> {

    let headers = new HttpHeaders()

    if (includes.length > 0) {
      headers = headers.set('X-Include', includes.join(','))
    }

    return this.http.get<OrderDetailResponseDTO>(
      `${this.endpoint}/${id}`,
      {headers}
    ).pipe(
      retry(1)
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
    let headers = new HttpHeaders();

    if (includes.length > 0) {
      headers = headers.set('X-Include', includes.join(','));
    }

    return this.http.post<OrderCalculateResponseDTO>(
      `${this.endpoint}/calculate`,
      payload,
      { headers },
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
