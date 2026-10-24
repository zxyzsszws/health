import { http } from './http';
import type { PageResult } from '@/types/api';

const BASE = '/v1/community';
export type TargetType = 'post' | 'product' | 'shop';
export interface Topic { id: string; name: string; description: string; icon: string | null; postCount: number; todayPostCount: number; sortOrder: number }
export interface Author { userId: string; name: string; tag: string | null; avatarUrl: string | null }
export interface Post {
  id: string; type: 'share' | 'qa'; title: string; summary: string; author: Author; createdAt: string;
  likeCount: number; commentCount: number; favoriteCount: number; viewCount: number; answeredCount: number | null;
  topicId: string; topicName: string; media: []; isTop: boolean; relatedProductCount: number; liked: boolean; favorited: boolean;
}
export interface RelatedProduct { productId: string; skuId?: string | null; remark?: string | null }
export interface ProductReference extends RelatedProduct { name: string; price: string | null; imageAlt: string | null; mainImageFileId: string | null; offShelf: boolean }
export interface Comment {
  id: string; postId: string; parentId: string | null; rootId: string | null; floorNo: number; replyNo: number;
  role: 'user' | 'author' | 'expert'; author: Author; expertTitle: string | null; organization: string | null;
  content: string; likeCount: number; liked: boolean; replyCount: number; accepted: boolean; status: string; createdAt: string; children: Comment[];
}
export interface PostDetail extends Post { content: string; tagNames: string[]; relatedProducts: ProductReference[]; status: string; publishedAt: string; lastCommentAt: string | null; disclosed: boolean; answers: Comment[] }
export interface Mine extends Post { status: string; auditStatus: string; auditReason: string | null; hitWords: string[] }
export interface PublishRequest { type: 'share' | 'qa'; title: string; content: string; topicId: string; tagNames: string[]; constitution?: string; disclosed: boolean; relatedProducts: RelatedProduct[] }
export interface Favorite { id: string; targetType: TargetType; targetId: string; title: string; url: string; offShelf: boolean; mainImageFileId: string | null; priceSnapshot: string | null; favoritedPrice: string | null; currentPrice: string | null; createdAt: string }
export const constitutionTags = ['平和质', '气虚质', '阳虚质', '阴虚质', '痰湿质', '湿热质', '血瘀质', '气郁质', '特禀质'];
export const listTopics = () => http.get<Topic[]>(`${BASE}/community-topic`);
export const listPosts = (params: { page: number; pageSize?: number; topicId?: string; type?: string; sortBy?: string }) => http.get<PageResult<Post>>(`${BASE}/community-post`, { params });
export const myPosts = (params: { page: number; status?: string }) => http.get<PageResult<Mine>>(`${BASE}/community-post/mine`, { params });
export const getPost = (id: string) => http.get<PostDetail>(`${BASE}/community-post/${id}`);
export const publishPost = (body: PublishRequest) => http.post<{ id: string; auditStatus: string }>(`${BASE}/community-post`, body);
export const deletePost = (id: string) => http.delete<void>(`${BASE}/community-post/${id}`);
export const listComments = (id: string, page = 1) => http.get<PageResult<Comment>>(`${BASE}/community-post/${id}/comments`, { params: { page } });
export const createComment = (id: string, body: { content: string; parentId?: string; role?: 'user' | 'expert'; expertTitle?: string; organization?: string }) => http.post<Comment>(`${BASE}/community-post/${id}/comments`, body);
export const deleteComment = (id: string) => http.delete<void>(`${BASE}/post-comment/${id}`);
export const acceptComment = (id: string, accepted: boolean) => http.put<void>(`${BASE}/post-comment/${id}/accepted`, { accepted });
export const setLike = (targetType: 'post' | 'comment', targetId: string, on: boolean) => on
  ? http.post<void>(`${BASE}/user-like`, { targetType, targetId })
  : http.delete<void>(`${BASE}/user-like`, { params: { targetType, targetId } });
export const setFavorite = (targetType: TargetType, targetId: string, on: boolean) => on
  ? http.post<void>(`${BASE}/user-favorite`, { targetType, targetId })
  : http.delete<void>(`${BASE}/user-favorite`, { params: { targetType, targetId } });
export const listFavorites = (targetType: TargetType, page = 1, pageSize = 20) => http.get<PageResult<Favorite>>(`${BASE}/user-favorite`, { params: { targetType, page, pageSize } });
