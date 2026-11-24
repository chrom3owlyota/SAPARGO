import gazelle from '../assets/vehicles/gazelle.webp';
import minivan from '../assets/vehicles/minivan.webp';
import porter from '../assets/vehicles/porter.webp';
import sedan from '../assets/vehicles/sedan.webp';
import truck from '../assets/vehicles/truck.webp';
import type { VehicleType } from '../types';

const vehicleImages: Record<VehicleType, string> = {
    CAR: sedan,
    MINIVAN: minivan,
    PORTER: porter,
    GAZELLE: gazelle,
    TRUCK: truck,
};

export function VehicleArt({ type = 'CAR', className = '' }: { type?: VehicleType; className?: string }) {
    return (
        <img
            className={`vehicle-art ${className}`}
            src={vehicleImages[type] ?? sedan}
            alt=""
            width={100}
            height={50}
        />
    );
}
