import { PublicId } from '../components/PublicId';
import { Link } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { query, request } from '../api';
import { DateTime, State } from '../components/ui';
import { ErrorState, ListEmpty, Pager, useListParams } from '../admin/common';
import type { Page } from '../types';
import { ComplaintDetails, type Complaint } from './ComplaintDetails';

export function ComplaintList() {
    const { params, page, size, setPage } = useListParams('', ['id']);
    const { t } = useLanguage();
    const { account } = useSession();
    const id = params.get('id');
    const url = query('/api/complaints', { page, size });
    const list = useQuery({
        queryKey: ['complaints', account?.id, url],
        queryFn: ({ signal }) => request<Page<Complaint>>(url, { signal }),
        enabled: !id,
    });
    function link(id?: string) {
        const next = new URLSearchParams(params);
        if (id) next.set('id', id);
        else next.delete('id');
        return '/complaints.html' + (next.size ? '?' + next : '');
    }
    if (id)
        return (
            <>
                <Link className="sg-inline-action" to={link()}>
                    {t('common.back')}
                </Link>
                <ComplaintDetails id={id} />
            </>
        );
    return (
        <>
            {list.isPending ? (
                <State />
            ) : list.isError ? (
                <ErrorState error={list.error} retry={() => void list.refetch()} />
            ) : (
                <>
                    {!list.data.items.length ? (
                        <ListEmpty
                            data={list.data}
                            filtered={false}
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
                                    {t('admin.kinds.' + c.orderType)} · {c.subject.name}
                                </p>
                                <PublicId value={c.orderPublicId} />
                                <DateTime value={c.createdAt} />
                            </article>
                        ))
                    )}
                    <Pager page={page} data={list.data} setPage={setPage} />
                </>
            )}
        </>
    );
}
