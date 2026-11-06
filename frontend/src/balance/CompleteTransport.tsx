import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { request } from '../api';
import { Action, Field } from '../components/ui';
import type { FreeTransport } from '../types';

export function CompleteTransport({ id, transport }: { id: string; transport: FreeTransport }) {
    const client = useQueryClient();
    const [amount, setAmount] = useState('');
    const [error, setError] = useState('');
    const variablePrice = transport.priceUnit !== 'PER_TRIP';
    return (
        <div className="balance-complete">
            {variablePrice && (
                <Field
                    id={`total-${id}`}
                    label="balance.finalPrice"
                    hint="balance.finalPriceHint"
                    error={error}
                >
                    <input
                        id={`total-${id}`}
                        className="sg-input"
                        inputMode="decimal"
                        value={amount}
                        onChange={(event) => {
                            setAmount(event.target.value);
                            setError('');
                        }}
                    />
                </Field>
            )}
            <Action
                label="freeTransport.requests.complete"
                confirm="freeTransport.requests.completeConfirm"
                variant="primary"
                action={async () => {
                    const normalized = amount.trim().replace(',', '.');
                    if (variablePrice && !/^\d{1,10}(\.\d{1,2})?$/.test(normalized)) {
                        setError('invalid');
                        return;
                    }
                    await request(`/api/free-transport-requests/${id}/complete`, {
                        method: 'POST',
                        body: variablePrice ? { totalPrice: normalized } : undefined,
                    });
                    client.removeQueries({ queryKey: ['contacts'] });
                    await client.invalidateQueries({ predicate: (query) => query.queryKey[0] !== 'account' });
                }}
            />
        </div>
    );
}
