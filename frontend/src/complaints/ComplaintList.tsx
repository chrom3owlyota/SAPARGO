import { PublicId } from '../components/PublicId';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { query, request } from '../api';
import { DateTime, Field, State } from '../components/ui';
import { ErrorState, ListEmpty, Pager, useListParams } from '../admin/common';
import type { Page } from '../types';
import { ComplaintDetails, reasons, type Complaint } from './ComplaintDetails';

export function ComplaintList({ admin = false }: { admin?: boolean }) {
    const { params, page, size, setPage, setSize, update } = useListParams('', ['id']);
    const { t } = useLanguage();
    const { account } = useSession();
    const id = params.get('id');
    const status = admin ? params.get('status') || '' : '';
    const reason = admin ? params.get('reason') || '' : '';
    const date = admin ? params.get('date') || '' : '';
    const path = admin ? '/api/admin/complaints' : '/api/complaints';
    const url = query(path, { status, reason, date, page, size });
    const list = useQuery({
        queryKey: ['complaints', account?.id, url],
        queryFn: ({ signal }) => request<Page<Complaint>>(url, { signal }),
        enabled: !id,
    });
    function link(id?: string) {
        const next = new URLSearchParams(params);
        if (id) next.set('id', id);
        else next.delete('id');
        return (admin ? '/admin.html' : '/complaints.html') + (next.size ? '?' + next : '');
    }
    const filter = update;
    if (id)
        return (
            <>
                <Link className="sg-inline-action" to={link()}>
                    {t('common.back')}
                </Link>
                <ComplaintDetails id={id} admin={admin} />
            </>
        );
    return (
        <>
            {admin && (
                <section className="sg-card integration-card admin-filters">
                    <Field id="complaint-status" label="admin.status">
                        <select
                            id="complaint-status"
                            className="sg-select"
                            value={status}
                            onChange={(e) => filter('status', e.target.value)}
                        >
                            <option value="">{t('admin.all')}</option>
                            {['NEW', 'IN_REVIEW', 'CLOSED'].map((s) => (
                                <option key={s} value={s}>
                                    {t('complaints.status.' + s)}
                                </option>
                            ))}
                        </select>
                    </Field>
                    <Field id="complaint-filter-reason" label="complaints.reason">
                        <select
                            id="complaint-filter-reason"
                            className="sg-select"
                            value={reason}
                            onChange={(e) => filter('reason', e.target.value)}
                        >
                            <option value="">{t('admin.all')}</option>
                            {reasons.map((r) => (
                                <option key={r} value={r}>
                                    {t('complaints.reasons.' + r)}
                                </option>
                            ))}
                        </select>
                    </Field>
                    <Field id="complaint-date" label="complaints.date">
                        <input
                            type="date"
                            className="sg-input"
                            id="complaint-date"
                            value={date}
                            onChange={(e) => filter('date', e.target.value)}
                        />
                    </Field>
                    <Link to="/admin.html?tab=complaints">{t('admin.resetFilters')}</Link>
                </section>
            )}
            {list.isPending ? (
                <State />
            ) : list.isError ? (
                <ErrorState error={list.error} retry={() => void list.refetch()} />
            ) : (
                <>
                    {!list.data.items.length ? (
                        <ListEmpty
                            data={list.data}
                            filtered={!!status || !!reason || !!date}
                            title="complaints.empty"
                            onFirstPage={() => setPage(0)}
                        />
                    ) : (
                        list.data.items.map((c) => (
                            <article key={c.id} className="sg-card integration-card complaint-card">
                                <span className="sg-chip">{t('complaints.status.' + c.status)}</span>
                                <h2>
                                    <Link to={link(c.id)}>{t('complaints.reasons.' + c.reason)}</Link>
                                </h2>
                                <p>
                                    {t('admin.kinds.' + c.orderType)} ·{' '}
                                    {admin ? c.author.name : c.subject.name}
                                </p>
                                <PublicId
                                    value={c.orderPublicId}
                                    href={
                                        admin
                                            ? `/admin.html?tab=orders&detailType=${c.orderType}&id=${c.orderId}`
                                            : undefined
                                    }
                                />
                                <DateTime value={c.createdAt} />
                            </article>
                        ))
                    )}
                    <Pager
                        page={page}
                        data={list.data}
                        setPage={setPage}
                        setSize={admin ? setSize : undefined}
                    />
                </>
            )}
        </>
    );
}
