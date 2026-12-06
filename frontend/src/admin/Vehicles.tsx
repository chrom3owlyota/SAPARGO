import type { ReactNode } from 'react';
import { RecordHeading } from './RecordHeading';
import { useLanguage } from '../i18n';
import { DateTime } from '../components/ui';
import { CatalogLabel, useCatalogOptions } from '../components/Catalog';
import { useColorName } from '../components/ColorSelect';
import { Photos } from '../components/Photos';
import { formatPlate } from '../components/licensePlate';
import type { Page } from '../types';
import { AdminLink, AdminSearch, FilterFacets, RecordWorkspace } from './Workspace';
import { ListEmpty, Pager, ReasonAction, Results, useAdmin, useListParams } from './common';

export interface AdminVehicle {
    id: string;
    type: string;
    brand: string;
    model: string;
    licensePlate: string;
    color: string;
    passengerCapacity: number;
    loadCapacityKg: string | number | null;
    bodyType: string | null;
    supportsAnimalTransport: boolean;
    owner: { id: string; name: string; email: string; phone: string | null };
    restricted: boolean;
    restrictedAt: string | null;
    restrictionReason: string | null;
    restrictedBy: { id: string; name: string } | null;
    createdAt: string;
}
const statuses = ['ACTIVE', 'RESTRICTED'];
const filterKeys = ['q', 'type', 'status'];

export function AdminVehicles() {
    const { t } = useLanguage();
    const { params, page, size, setPage, setSize, update } = useListParams('', ['id']);
    const filter = Object.fromEntries([...params].filter(([key]) => filterKeys.includes(key)));
    const result = useAdmin<Page<AdminVehicle>>('vehicles', { ...filter, page, size });
    const types = useCatalogOptions('VEHICLE_TYPE', undefined, filter.type).options;
    return (
        <RecordWorkspace
            tab="vehicles"
            items={result.data?.items}
            filters={
                <>
                    <AdminSearch
                        label={t('adminVehicles.search')}
                        value={filter.q || ''}
                        onSubmit={(value) => update('q', value)}
                    />
                    <FilterFacets
                        onChange={update}
                        groups={[
                            {
                                key: 'type',
                                label: t('vehicle.fields.type'),
                                value: filter.type || '',
                                options: [
                                    ['', t('admin.all')],
                                    ...types.map((option) => [option.value, option.label] as const),
                                ],
                            },
                            {
                                key: 'status',
                                label: t('admin.status'),
                                value: filter.status || '',
                                options: [
                                    ['', t('admin.all')],
                                    ...statuses.map(
                                        (value) => [value, t('adminVehicles.statuses.' + value)] as const,
                                    ),
                                ],
                            },
                        ]}
                    />
                </>
            }
            row={(item) => ({
                id: item.id,
                title: `${item.brand} ${item.model}`,
                meta: `${formatPlate(item.licensePlate)} · ${item.owner.name}`,
                value: t('adminVehicles.statuses.' + (item.restricted ? 'RESTRICTED' : 'ACTIVE')),
                icon: 'truck',
            })}
            listState={
                <Results result={result}>
                    {(data) => (
                        <ListEmpty
                            data={data}
                            filtered={Object.keys(filter).length > 0}
                            onFirstPage={() => setPage(0)}
                        />
                    )}
                </Results>
            }
            footer={<Pager page={page} data={result.data} setPage={setPage} setSize={setSize} />}
            detail={(id, item) => <VehicleDetails id={id} item={item} />}
        />
    );
}

function VehicleDetails({ id, item }: { id: string; item?: AdminVehicle }) {
    const fetched = useAdmin<AdminVehicle>('vehicles/' + encodeURIComponent(id));
    const vehicle = fetched.data ?? item;
    if (!vehicle) return <Results result={fetched}>{() => null}</Results>;
    return <VehicleCard vehicle={vehicle} />;
}

function VehicleCard({ vehicle }: { vehicle: AdminVehicle }) {
    const { t } = useLanguage();
    const colorName = useColorName();
    const plate = formatPlate(vehicle.licensePlate);
    const target = `${vehicle.brand} ${vehicle.model} · ${plate}`;
    const rows: [string, ReactNode][] = [
        ['vehicle.fields.type', <CatalogLabel kind="VEHICLE_TYPE" code={vehicle.type} />],
        ['vehicle.fields.licensePlate', plate],
        ['vehicle.fields.color', colorName(vehicle.color)],
        ['vehicle.fields.passengerCapacity', vehicle.passengerCapacity],
    ];
    if (vehicle.loadCapacityKg != null) rows.push(['vehicle.fields.loadCapacityKg', vehicle.loadCapacityKg]);
    if (vehicle.bodyType) rows.push(['vehicle.fields.bodyType', t(`bodyType.${vehicle.bodyType}`)]);
    rows.push([
        'profileUi.vehicleAnimalTitle',
        t(vehicle.supportsAnimalTransport ? 'common.yes' : 'common.no'),
    ]);
    return (
        <article className="sg-card integration-card admin-vehicle">
            <RecordHeading
                kind="vehicles"
                icon="truck"
                reference={plate}
                title={`${vehicle.brand} ${vehicle.model}`}
                status={
                    <span className="sg-chip" data-status={vehicle.restricted ? 'RESTRICTED' : 'ACTIVE'}>
                        {t('adminVehicles.statuses.' + (vehicle.restricted ? 'RESTRICTED' : 'ACTIVE'))}
                    </span>
                }
            />
            <dl className="admin-vehicle__info">
                {rows.map(([label, value]) => (
                    <div key={label}>
                        <dt>{t(label)}</dt>
                        <dd>{value}</dd>
                    </div>
                ))}
                <div>
                    <dt>{t('adminVehicles.owner')}</dt>
                    <dd>
                        <AdminLink to={'/admin.html?tab=users&id=' + encodeURIComponent(vehicle.owner.id)}>
                            {vehicle.owner.name}
                        </AdminLink>
                        <span className="sg-muted">
                            {' · '}
                            {[vehicle.owner.email, vehicle.owner.phone].filter(Boolean).join(' · ')}
                        </span>
                    </dd>
                </div>
                <div>
                    <dt>{t('adminVehicles.added')}</dt>
                    <dd>
                        <DateTime value={vehicle.createdAt} />
                    </dd>
                </div>
            </dl>
            <section className="admin-vehicle__photos" aria-label={t('profileUi.vehiclePhotos')}>
                <h3>{t('profileUi.vehiclePhotos')}</h3>
                <Photos ownerType="VEHICLE" ownerId={vehicle.id} />
            </section>
            {vehicle.restricted ? (
                <section className="admin-vehicle__restriction" role="status">
                    <h3>{t('adminVehicles.restrictedTitle')}</h3>
                    <p>{vehicle.restrictionReason}</p>
                    <p className="sg-muted">
                        {vehicle.restrictedAt && <DateTime value={vehicle.restrictedAt} />}
                        {vehicle.restrictedBy && ` · ${vehicle.restrictedBy.name}`}
                    </p>
                    <ReasonAction
                        label="adminVehicles.lift"
                        target={target}
                        path={`/api/admin/vehicles/${vehicle.id}/restriction/lift`}
                    />
                </section>
            ) : (
                <section className="admin-vehicle__restriction">
                    <p className="sg-hint">{t('adminVehicles.restrictHint')}</p>
                    <ReasonAction
                        label="adminVehicles.restrict"
                        target={target}
                        path={`/api/admin/vehicles/${vehicle.id}/restriction`}
                    />
                </section>
            )}
            <AdminLink
                className="sg-inline-action"
                to={'/admin.html?tab=actions&targetType=VEHICLE&targetId=' + encodeURIComponent(vehicle.id)}
            >
                {t('adminVehicles.history')}
            </AdminLink>
        </article>
    );
}
