import type { Person, Place } from '../types';

export type ChatOrderType =
    'PASSENGER' | 'PARCEL' | 'CARGO' | 'ANIMALS' | 'PARCEL_ORDER' | 'RIDE' | 'FREE_TRANSPORT';
export interface ChatSummary {
    orderType: ChatOrderType;
    orderId: string;
    orderStatus: string;
    canSend: boolean;
    myRole: 'CUSTOMER' | 'DRIVER';
    interlocutor: Person;
    from: string | null;
    to: string | null;
    departureAt: string | null;
    date: string | null;
    lastMessage: { id: number; text: string; mine: boolean; automatic: boolean; createdAt: string } | null;
    unreadCount: number;
    lastActivityAt: string | null;
}
export interface ChatHeader {
    orderType: ChatOrderType;
    orderId: string;
    orderStatus: string;
    canSend: boolean;
    myRole: 'CUSTOMER' | 'DRIVER';
    interlocutor: Person;
    conditions: {
        from: Place | null;
        to: Place | null;
        area: Place | null;
        departureAt: string | null;
        date: string | null;
    } | null;
    link: string | null;
    lastMessageId: number;
    lastReadMessageId: number;
    unreadCount: number;
    interlocutorLastReadMessageId?: number;
}
export interface ChatMessage {
    id: number;
    senderId: string;
    senderRole: 'CUSTOMER' | 'DRIVER';
    mine: boolean;
    text: string;
    createdAt: string;
    clientMessageId: string | null;
    automatic: boolean;
}
export interface ChatMessagePage {
    items: ChatMessage[];
    hasMore: boolean;
    interlocutorLastReadMessageId?: number;
}
export interface PendingMessage {
    clientMessageId: string;
    text: string;
    createdAt: string;
    failed: string;
}
