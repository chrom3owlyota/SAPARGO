import { PublicId } from '../components/PublicId';
import { CompleteTransport } from '../balance/CompleteTransport';
import { ListingBadges } from '../promotions/PromotionCard';
import { OwnerPromotions } from '../promotions/PromotionPanels';
import { DateInput } from '../components/DateInput';
import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { allPages, ApiError, request } from '../api';
import { useLanguage } from '../i18n';
import { useSession } from '../session';
import { Action, Avatar, DateTime, Field, FormError, Guest, State, Status, today } from '../components/ui';
import { Contacts } from '../components/Contacts';
import { ChatLink } from '../chat/ChatLink';
import { RouteMap } from '../components/RouteMap';
import { MapBoundary } from '../components/MapBoundary';
import { PhoneField, usePhone } from '../components/PhoneField';
import type { FreeTransport, FreeTransportRequest } from '../types';
import { LocationTitle, Period, Price, TransportStatus, VehicleLabel } from './components';
import { OrderHistory } from '../components/OrderHistory';
import { OrderReview } from '../components/Reviews';
import { FavoriteButton } from '../components/Favorites';
import { Photos } from '../components/Photos';

export default function FreeTransportDetails({ item }: { item: FreeTransport }) {
    const { account, role, setRole } = useSession();
    const { t } = useLanguage();
    const client = useQueryClient();
    const author = account?.id === item.driver.id;
    const requests = useQuery({
        queryKey: ['free-requests', account?.id, item.id, author],
        enabled: !!account,
        queryFn: ({ signal }) =>
            allPages<FreeTransportRequest>(
                author ? `/api/free-transports/${item.id}/requests` : '/api/my/free-transport-requests',
                author ? {} : { freeTransportId: item.id },
                signal,
            ),
    });
    async function changed(path: string) {
        try {
            await request(path, { method: 'POST' });
        } finally {
            client.removeQueries({ queryKey: ['contacts'] });
            await client.invalidateQueries({ predicate: (query) => query.queryKey[0] !== 'account' });
        }
    }
    const activeRequest = requests.data?.some((entry) => ['PENDING', 'ACCEPTED'].includes(entry.status));
    return (
        <div className="details-layout">
            <div className="details-main">
                <article className="sg-card details-card">
                    <div className="publication-tools">
                        <PublicId value={item.publicId} />
                        <FavoriteButton type="free-transport" id={item.id} />
                    </div>
                    <div className="details-head">
                        <div className="details-head__chips">
                            <span className="sg-chip">{t('freeTransport.title')}</span>
                            <TransportStatus item={item} />
                            <ListingBadges type="FREE_TRANSPORT" id={item.id} />
                            {author && <span className="sg-chip">{t('details.yours')}</span>}
                        </div>
                        <h1 className="sg-route details-head__route">
                            <LocationTitle item={item} />
                        </h1>
                        <p className="sg-muted">{t(`freeTransport.modes.${item.mode}`)}</p>
                        <Period item={item} />
                    </div>
                    <div className="details-map">
                        <MapBoundary>
                            <RouteMap from={item.from} to={item.to} area={item.area} />
                        </MapBoundary>
                    </div>
                    <Photos ownerType="VEHICLE" ownerId={item.vehicle.id} />
                    <dl className="details-info">
                        {item.contactMethod && (
                            <div className="details-info__row">
                                <dt>{t('fields.contactMethod')}</dt>
                                <dd>{t(`contactMethod.${item.contactMethod}`)}</dd>
                            </div>
                        )}
                        <div className="details-info__row">
                            <dt>{t('freeTransport.vehicle')}</dt>
                            <dd>
                                <VehicleLabel vehicle={item.vehicle} />
                            </dd>
                        </div>
                        <div className="details-info__row">
                            <dt>{t('vehicle.fields.passengerCapacity')}</dt>
                            <dd>{item.vehicle.passengerCapacity}</dd>
                        </div>
                        {item.vehicle.loadCapacityKg != null && (
                            <div className="details-info__row">
                                <dt>{t('vehicle.fields.loadCapacityKg')}</dt>
                                <dd>{item.vehicle.loadCapacityKg}</dd>
                            </div>
                        )}
                        {item.vehicle.bodyType && (
                            <div className="details-info__row">
                                <dt>{t('vehicle.fields.bodyType')}</dt>
                                <dd>{t(`bodyType.${item.vehicle.bodyType}`)}</dd>
                            </div>
                        )}
                        <div className="details-info__row">
                            <dt>{t('freeTransport.price')}</dt>
                            <dd>
                                <Price item={item} />
                            </dd>
                        </div>
                    </dl>
                </article>
                {author && <OwnerPromotions type="free-transport" id={item.id} />}
                {item.conditions && (
                    <section className="sg-card details-panel">
                        <h2 className="details-panel__title">{t('freeTransport.conditions')}</h2>
                        <p className="details-comment">{item.conditions}</p>
                    </section>
                )}
                <section className="sg-card details-panel">
                    <h2 className="details-panel__title">
                        {t(author ? 'freeTransport.requests.incoming' : 'freeTransport.requests.title')}
                    </h2>
                    {!account ? (
                        <Guest next={`/details.html?type=free-transport&id=${item.id}`} />
                    ) : requests.isPending ? (
                        <State />
                    ) : requests.isError ? (
                        <State state="error" retry={() => void requests.refetch()} />
                    ) : (
                        <>
                            {!requests.data.length && (
                                <p className="details-hint">{t('freeTransport.requests.empty')}</p>
                            )}
                            {requests.data.map((entry) => (
                                <article
                                    key={entry.id}
                                    className="free-transport-request"
                                    id={`request-${entry.id}`}
                                >
                                    <div className="free-transport-request-head">
                                        <Link
                                            to={`/user.html?id=${entry.client.id}`}
                                            className="sg-person-link"
                                        >
                                            {entry.client.name}
                                        </Link>
                                        <Status kind="freeTransportRequest" status={entry.status} />
                                    </div>
                                    <p>
                                        <DateTime value={entry.date} dateOnly />
                                    </p>
                                    <p className="details-comment">{entry.description}</p>
                                    <PublicId value={entry.publicId} />
                                    <OrderHistory type="FREE_TRANSPORT" id={entry.id} />
                                    {entry.comment && (
                                        <p className="details-comment sg-muted">{entry.comment}</p>
                                    )}
                                    {entry.status === 'ACCEPTED' && (
                                        <p className="sg-hint">{t('freeTransport.requests.acceptedHint')}</p>
                                    )}
                                    <div className="free-transport-request-actions">
                                        {(author && entry.status === 'PENDING'
                                            ? ['accept', 'reject']
                                            : []
                                        ).map((action) => (
                                            <Action
                                                key={action}
                                                label={`freeTransport.requests.${action}`}
                                                confirm={`freeTransport.requests.${action}Confirm`}
                                                variant={action === 'accept' ? 'primary' : 'outline'}
                                                action={() =>
                                                    changed(
                                                        `/api/free-transport-requests/${entry.id}/${action}`,
                                                    )
                                                }
                                            />
                                        ))}
                                        {['PENDING', 'ACCEPTED'].includes(entry.status) && (
                                            <Action
                                                label="freeTransport.requests.cancel"
                                                confirm="freeTransport.requests.cancelConfirm"
                                                variant="danger"
                                                action={() =>
                                                    changed(`/api/free-transport-requests/${entry.id}/cancel`)
                                                }
                                            />
                                        )}
                                        {author && entry.status === 'ACCEPTED' && (
                                            <CompleteTransport id={entry.id} transport={item} />
                                        )}
                                        {['ACCEPTED', 'COMPLETED'].includes(entry.status) && (
                                            <Contacts
                                                path={`/api/free-transport-requests/${entry.id}/contacts`}
                                            />
                                        )}
                                        {['ACCEPTED', 'COMPLETED'].includes(entry.status) && (
                                            <ChatLink type="FREE_TRANSPORT" id={entry.id} />
                                        )}
                                    </div>
                                    {entry.status === 'COMPLETED' && (
                                        <OrderReview
                                            type="freeTransportRequest"
                                            id={entry.id}
                                            recipient={author ? entry.client : item.driver}
                                        />
                                    )}
                                </article>
                            ))}
                            {!author &&
                                item.active &&
                                !activeRequest &&
                                account.roles.includes('CLIENT') &&
                                (role === 'driver' ? (
                                    <Action label="shell.client" action={async () => setRole('client')} />
                                ) : (
                                    <RequestForm item={item} />
                                ))}
                        </>
                    )}
                </section>
            </div>
            <aside className="details-aside">
                <section className="sg-card details-panel">
                    <h2 className="details-panel__title">{t('freeTransport.state')}</h2>
                    <p className="details-hint">
                        {t(item.active ? 'freeTransport.activeHint' : 'freeTransport.closedHint')}
                    </p>
                    {author && (item.active || item.status === 'BOOKED') && (
                        <Action
                            label="freeTransport.withdraw"
                            confirm="freeTransport.withdrawConfirm"
                            variant="danger"
                            className="sg-btn--block"
                            action={() => changed(`/api/free-transports/${item.id}/withdraw`)}
                        />
                    )}
                </section>
                <section className="sg-card details-panel">
                    <h2 className="details-panel__title">{t('freeTransport.driver')}</h2>
                    <div className="details-person">
                        <Avatar name={item.driver.name} userId={item.driver.id} />
                        <Link className="sg-person-link" to={`/user.html?id=${item.driver.id}`}>
                            {item.driver.name}
                        </Link>
                    </div>
                </section>
            </aside>
        </div>
    );
}

function RequestForm({ item }: { item: FreeTransport }) {
    const { t } = useLanguage();
    const client = useQueryClient();
    const phone = usePhone();
    const [values, setValues] = useState({ date: '', description: '', comment: '' });
    const [errors, setErrors] = useState<Record<string, string>>({});
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current) return;
        const invalid: Record<string, string> = {};
        const date = Date.parse(`${values.date}T00:00:00+06:00`);
        if (!values.date) invalid.date = 'required';
        else if (values.date < today()) invalid.date = 'date_not_past';
        else if (
            !Number.isFinite(date) ||
            Date.parse(item.availableFrom) >= date + 86400000 ||
            Date.parse(item.availableUntil) <= date
        )
            invalid.date = 'outside_availability';
        if (!values.description.trim()) invalid.description = 'required';
        for (const name of ['description', 'comment'] as const)
            if (values[name].trim().length > 1000) invalid[name] = 'too_long';
        setErrors(invalid);
        setError(undefined);
        if (!phone.validate() || Object.keys(invalid).length) return;
        lock.current = true;
        setBusy(true);
        try {
            await phone.save();
            await request(`/api/free-transports/${item.id}/requests`, {
                method: 'POST',
                body: {
                    date: values.date,
                    description: values.description.trim(),
                    comment: values.comment.trim() || null,
                },
            });
            await client.invalidateQueries({ predicate: (query) => query.queryKey[0] !== 'account' });
        } catch (caught) {
            setError(caught);
            if (caught instanceof ApiError) setErrors(caught.fieldErrors);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    return (
        <form className="free-transport-request-form" noValidate onSubmit={submit}>
            <FormError error={error} />
            <Field id="free-request-date" name="date" label="freeTransport.requests.date" error={errors.date}>
                <DateInput
                    id="free-request-date"
                    error={errors.date}
                    value={values.date}
                    min={[today(), item.availableFrom.slice(0, 10)].sort().at(-1)}
                    max={new Date(Date.parse(item.availableUntil) + 21600000 - 1).toISOString().slice(0, 10)}
                    onChange={(date) => setValues({ ...values, date })}
                />
            </Field>
            {(['description', 'comment'] as const).map((name) => (
                <Field
                    key={name}
                    id={`free-request-${name}`}
                    name={name}
                    label={`freeTransport.requests.${name}`}
                    error={errors[name]}
                >
                    <textarea
                        id={`free-request-${name}`}
                        className="sg-textarea"
                        name={name}
                        rows={name === 'description' ? 3 : 2}
                        maxLength={1000}
                        value={values[name]}
                        onChange={(event) => setValues({ ...values, [name]: event.target.value })}
                    />
                </Field>
            ))}
            <p className="sg-hint">{t('freeTransport.requests.textLimit')}</p>
            <PhoneField phone={phone} />
            <button className="sg-btn sg-btn--primary" type="submit" disabled={busy} aria-busy={busy}>
                {t('freeTransport.requests.send')}
            </button>
        </form>
    );
}
