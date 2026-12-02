export interface UserOverview {
  id: string;
  name: string;
  email: string;
  isBlocked: boolean;
  ordersCount: number;
  totalSpent: number;
  lastActivityAt: string | null;
}

export interface UsersSearchResponse {
  items: UserOverview[];
  page: number;
  size: number;
  totalCount: number;
  totalPages: number;
}
