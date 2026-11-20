import { useState } from 'react';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { request } from '../api';
import { Modal, State } from '../components/ui';
import { PromotionRow } from './PromotionPanels';
import type { Promotion } from './api';
export interface ServicePayment {
    promotionId?: string | null;
    serviceKind?: string | null;
    listingType?: string | null;
    listingId?: string | null;
    requestId?: string | null;
}
export function ServicePaymentLink({
    operation,
    admin = false,
}: {
    operation: ServicePayment;
    admin?: boolean;
}) {
    const { t } = useLanguage();
    const [open, setOpen] = useState(false);
    if (!operation.promotionId) return null;
    const label = (
        <>
            {t('balance.types.SERVICE_PAYMENT')}: {t(`promotion.kinds.${operation.serviceKind}`)}
        </>
    );
    return (
        <div className="balance-links">
            {admin ? (
                <Link
                    className="sg-inline-action"
                    to={`/admin.html?tab=promotions&view=requests&id=${operation.promotionId}`}
                >
                    {label}
                </Link>
            ) : (
                <button type="button" className="sg-inline-action" onClick={() => setOpen(true)}>
                    {label}
                </button>
            )}
            {open && (
                <Modal title="promotion.history" onClose={() => setOpen(false)}>
                    <PromotionReceipt id={operation.promotionId} />
                </Modal>
            )}
        </div>
    );
}
function PromotionReceipt({ id }: { id: string }) {
    const { account } = useSession();
    const result = useQuery({
        queryKey: ['promotions', 'receipt', account?.id, id],
        queryFn: ({ signal }) => request<Promotion>(`/api/promotions/${id}`, { signal }),
    });
    if (result.isPending) return <State />;
    if (result.isError) return <State state="error" retry={() => void result.refetch()} />;
    return <PromotionRow item={result.data} available={false} />;
}
