import type { VehicleType } from '../types';

export function VehicleArt({ type = 'CAR', className = '' }: { type?: VehicleType; className?: string }) {
    const cargo = type === 'PORTER' || type === 'GAZELLE' || type === 'TRUCK';
    const van = type === 'MINIVAN';
    const large = type === 'TRUCK';
    return (
        <svg
            className={`vehicle-art ${className}`}
            viewBox="0 0 240 120"
            aria-hidden="true"
            focusable="false"
        >
            <ellipse cx="120" cy="103" rx="103" ry="6" fill="#e9e3df" />
            {cargo ? (
                <>
                    <path
                        d={type === 'PORTER' ? 'M20 55h116v38H20Z' : 'M20 24h116v69H20Z'}
                        fill={type === 'PORTER' ? '#f6d0ad' : '#f7e6d6'}
                        stroke="#bc8e6b"
                        strokeWidth="2.5"
                        strokeLinejoin="round"
                    />
                    <path
                        d="M20 80h116M36 62v18M58 62v18M80 62v18M102 62v18"
                        stroke="#d9b08e"
                        strokeWidth="2"
                    />
                    <path
                        d="M136 43h37q7 0 12 7l23 28h11v16h-83Z"
                        fill="#e6a776"
                        stroke="#ad744d"
                        strokeWidth="2.5"
                        strokeLinejoin="round"
                    />
                    <path d="M145 50h25q5 0 9 5l14 18h-48Z" fill="#d8e4e6" stroke="#ad744d" strokeWidth="2" />
                    <path d="M145 80h10M207 84h11" stroke="#fff8ed" strokeWidth="4" strokeLinecap="round" />
                    <path d="M21 94h199" stroke="#6c6966" strokeWidth="5" strokeLinecap="round" />
                </>
            ) : (
                <>
                    <path
                        d={
                            van
                                ? 'M26 82V42q0-10 12-10h111q11 0 17 10l22 33 19 6q8 3 8 11v5H24v-9q0-4 2-6Z'
                                : 'M23 80 48 71l27-30q5-6 14-6h45q9 0 15 7l27 31 30 7q10 3 10 12v5H23Z'
                        }
                        fill="#f2bf94"
                        stroke="#b3815e"
                        strokeWidth="2.5"
                        strokeLinejoin="round"
                    />
                    <path
                        d={
                            van
                                ? 'M37 41h35v29H37ZM80 41h34v29H80ZM123 41h24q5 0 10 7l15 22h-49Z'
                                : 'M86 43h20v27H59l22-24q2-3 5-3ZM115 43h18q5 0 10 6l18 21h-46Z'
                        }
                        fill="#d8e4e6"
                        stroke="#b3815e"
                        strokeWidth="2"
                        strokeLinejoin="round"
                    />
                    <path d="M29 90h180" stroke="#df9e6d" strokeWidth="5" />
                    <path d="M107 76v15M162 77v14" stroke="#d69b70" strokeWidth="2" />
                    <path d="M91 78h8M146 78h8" stroke="#926b50" strokeWidth="3" strokeLinecap="round" />
                    <path d="M201 81h10v6h-10Z" fill="#fff4d8" />
                    <path d="M25 81h7v6h-7Z" fill="#c97967" />
                </>
            )}
            {[cargo ? 66 : 61, ...(large ? [95] : []), 184].map((x) => (
                <g key={x}>
                    <circle cx={x} cy="95" r="14" fill="#545958" />
                    <circle cx={x} cy="95" r="7" fill="#f1ece6" />
                    <circle cx={x} cy="95" r="2.5" fill="#a6aaa6" />
                </g>
            ))}
        </svg>
    );
}
