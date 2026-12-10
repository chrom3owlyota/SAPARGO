import { useEffect, useRef } from 'react';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import { DateTime, Icon, State } from '../components/ui';
import { PublicId } from '../components/PublicId';
import {
    BalanceMoney,
    isUuid,
    listingLink,
    operationComment,
    operationIcon,
    operationLabel,
    operationPurpose,
    operationStatus,
    operationTone,
    type Operation,
} from './operation';

export function OperationDetails({ id, onClose }: { id: string; onClose: () => void }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const ref = useRef<HTMLDialogElement>(null);
    const detail = useQuery({
        queryKey: ['balance-operation', account?.id, id],
        queryFn: ({ signal }) =>
            request<Operation>(`/api/balance/operations/${encodeURIComponent(id)}`, { signal }),
    });
    useEffect(() => {
        const dialog = ref.current;
        dialog?.showModal();
        return () => dialog?.close();
    }, []);
    function close() {
        ref.current?.close();
        onClose();
    }
    const operation = detail.data;
    return (
        <dialog
            ref={ref}
            className="sg-sheet balance-sheet"
            aria-label={t('balance.operation')}
            onCancel={(event) => {
                event.preventDefault();
                close();
            }}
            onClick={(event) => {
                if (event.target === event.currentTarget) close();
            }}
        >
            <div className="sg-sheet__body">
                <span className="sg-sheet__grab" aria-hidden="true" />
                <button
                    className="sg-icon-btn balance-sheet__close"
                    type="button"
                    aria-label={t('common.close')}
                    onClick={close}
                >
                    <Icon name="close" />
                </button>
                {detail.isPending ? (
                    <State />
                ) : detail.isError ? (
                    <State state="error" retry={() => void detail.refetch()} />
                ) : (
                    operation && <OperationBody operation={operation} onClose={close} />
                )}
            </div>
        </dialog>
    );
}

function OperationBody({ operation, onClose }: { operation: Operation; onClose: () => void }) {
    const { t } = useLanguage();
    const status = operationStatus(operation);
    const comment = operationComment(operation);
    const link = listingLink(operation);
    return (
        <>
            <div className="balance-sheet__head">
                <span className={`balance-icon balance-icon--${operationTone(operation)}`} aria-hidden="true">
                    <Icon name={operationIcon(operation)} size={22} />
                </span>
                <div className="balance-sheet__title">
                    <p>
                        {operation.type === 'COMMISSION'
                            ? t('balanceUi.types.COMMISSION')
                            : `${t(`balanceUi.types.${operation.type}`)}: ${t(operationLabel(operation))}`}
                    </p>
                    <h2>
                        <BalanceMoney value={operation.amount} signed />
                    </h2>
                </div>
            </div>
            <span className={`balance-status balance-status--${status}`}>
                {t(`balanceUi.statuses.${status}`)}
            </span>
            <dl className="balance-facts">
                <div>
                    <dt>{t('balanceUi.date')}</dt>
                    <dd>
                        <DateTime value={operation.createdAt} />
                    </dd>
                </div>
                <div>
                    <dt>{t('balanceUi.purpose')}</dt>
                    <dd>{t(operationPurpose(operation))}</dd>
                </div>
                {operation.listingId && (
                    <div className="balance-facts__code">
                        <dt>{t('balanceUi.listingId')}</dt>
                        <dd>
                            <PublicId
                                value={operation.listingId}
                                displayValue={operation.listingId}
                                copyValue={operation.listingId}
                            />
                        </dd>
                    </div>
                )}
                {operation.orderAmount != null && (
                    <div>
                        <dt>{t('balance.orderAmount')}</dt>
                        <dd>
                            <BalanceMoney value={operation.orderAmount} />
                        </dd>
                    </div>
                )}
                {operation.type === 'COMMISSION' && (
                    <div>
                        <dt>{t('balance.rate')}</dt>
                        <dd>
                            {operation.commissionEnabled
                                ? `${operation.commissionPercent}%`
                                : t('balance.disabled')}
                        </dd>
                    </div>
                )}
                <div>
                    <dt>{t('balanceUi.after')}</dt>
                    <dd>
                        <BalanceMoney value={operation.balanceAfter} />
                    </dd>
                </div>
                {isUuid(operation.id) ? (
                    <div className="balance-facts__code">
                        <dt>{t('balanceUi.number')}</dt>
                        <dd>
                            <PublicId
                                value={operation.id}
                                displayValue={operation.id}
                                copyValue={operation.id}
                            />
                        </dd>
                    </div>
                ) : (
                    <div>
                        <dt>{t('balanceUi.number')}</dt>
                        <dd>№ {operation.id}</dd>
                    </div>
                )}
            </dl>
            {comment && (
                <section className="balance-comment">
                    <h3>{t('balanceUi.comment')}</h3>
                    <p>{comment}</p>
                </section>
            )}
            <div className="balance-sheet__actions">
                {link ? (
                    <Link className="sg-btn sg-btn--primary" to={link}>
                        {t('balanceUi.goToListing')}
                    </Link>
                ) : (
                    operation.orderLink && (
                        <Link className="sg-btn sg-btn--primary" to={operation.orderLink}>
                            {t('balance.order')}
                        </Link>
                    )
                )}
                <button type="button" className="sg-btn balance-sheet__dismiss" onClick={onClose}>
                    {t('common.close')}
                </button>
            </div>
        </>
    );
}
