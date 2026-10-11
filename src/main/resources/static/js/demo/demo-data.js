export const DEMO_PASSWORD = 'demo12345';

export const demoPlaces = [
    { label: 'Бишкек', latitude: 42.8746, longitude: 74.5698, localityKey: 'demo:bishkek', localityName: 'Бишкек' },
    { label: 'Бишкек, Западный автовокзал', latitude: 42.8771, longitude: 74.5617, localityKey: 'demo:bishkek', localityName: 'Бишкек' },
    { label: 'Бишкек, Асанбай', latitude: 42.8213, longitude: 74.6302, localityKey: 'demo:bishkek', localityName: 'Бишкек' },
    { label: 'Бишкек, 7 микрорайон', latitude: 42.8385, longitude: 74.6143, localityKey: 'demo:bishkek', localityName: 'Бишкек' },
    { label: 'Бишкек, Восток-5', latitude: 42.8301, longitude: 74.6672, localityKey: 'demo:bishkek', localityName: 'Бишкек' },
    { label: 'Нарын', latitude: 41.4287, longitude: 75.9911, localityKey: 'demo:naryn', localityName: 'Нарын' },
    { label: 'Ош', latitude: 40.5283, longitude: 72.7985, localityKey: 'demo:osh', localityName: 'Ош' },
    { label: 'Каракол', latitude: 42.4907, longitude: 78.3936, localityKey: 'demo:karakol', localityName: 'Каракол' },
    { label: 'Чолпон-Ата', latitude: 42.6497, longitude: 77.0820, localityKey: 'demo:cholpon-ata', localityName: 'Чолпон-Ата' },
    { label: 'Талас', latitude: 42.5228, longitude: 72.2427, localityKey: 'demo:talas', localityName: 'Талас' },
    { label: 'Джалал-Абад', latitude: 40.9333, longitude: 73.0000, localityKey: 'demo:jalal-abad', localityName: 'Джалал-Абад' },
    { label: 'Балыкчы', latitude: 42.4600, longitude: 76.1872, localityKey: 'demo:balykchy', localityName: 'Балыкчы' },
    { label: 'Кочкор', latitude: 42.2155, longitude: 75.7553, localityKey: 'demo:kochkor', localityName: 'Кочкор' },
    { label: 'Токмок', latitude: 42.8421, longitude: 75.3015, localityKey: 'demo:tokmok', localityName: 'Токмок' },
    { label: 'Кант', latitude: 42.8911, longitude: 74.8508, localityKey: 'demo:kant', localityName: 'Кант' }
];

const place = label => demoPlaces.find(item => item.label === label);

export const demoUsers = [
    {
        id: 1, name: 'Азамат', email: 'azamat@demo.kg', phone: '+996700111222', roles: ['CLIENT', 'DRIVER'], language: 'ru',
        vehicle: { id: 1, type: 'CAR', brand: 'Toyota', model: 'Camry', color: 'Белый', licensePlate: '01KG 123 ABC', passengerCapacity: 4, loadCapacityKg: null, bodyType: null }
    },
    {
        id: 2, name: 'Айгуль', email: 'aigul@demo.kg', phone: null, roles: ['CLIENT'], language: 'ru', vehicle: null
    },
    {
        id: 3, name: 'Жоомарт', email: 'joomart@demo.kg', phone: '+996555333444', roles: ['CLIENT', 'DRIVER'], language: 'ru',
        vehicle: { id: 2, type: 'PORTER', brand: 'Hyundai', model: 'Porter II', color: 'Синий', licensePlate: '01KG 456 DEF', passengerCapacity: 2, loadCapacityKg: '1000.000', bodyType: 'CLOSED' }
    },
    {
        id: 4, name: 'Нурлан', email: 'nurlan@demo.kg', phone: '+996777555666', roles: ['CLIENT', 'DRIVER'], language: 'ru',
        vehicle: { id: 3, type: 'MINIVAN', brand: 'Honda', model: 'Odyssey', color: 'Серебристый', licensePlate: '02KG 789 GHI', passengerCapacity: 6, loadCapacityKg: null, bodyType: null }
    },
    {
        id: 5, name: 'Бакыт', email: 'bakyt@demo.kg', phone: '+996700777888', roles: ['CLIENT'], language: 'ru', vehicle: null
    },
    {
        id: 6, name: 'Таалай', email: 'taalai@demo.kg', phone: '+996550999000', roles: ['CLIENT', 'DRIVER'], language: 'ru',
        vehicle: { id: 4, type: 'PORTER', brand: 'Hyundai', model: 'Porter II', color: 'Белый', licensePlate: '01KG 321 JKL', passengerCapacity: 2, loadCapacityKg: '1000.000', bodyType: 'OPEN' }
    },
    {
        id: 7, name: 'Сезим', email: 'sezim@demo.kg', phone: '+996701222333', roles: ['CLIENT'], language: 'ru', vehicle: null
    }
];

export const demoTrips = [
    { id: 1, driverId: 1, from: place('Бишкек, Западный автовокзал'), to: place('Нарын'), day: 1, time: '11:00', offeredSeats: 3, pricePerPassenger: '700.00', allowsParcels: true, allowsBaggage: true, comment: 'Выезжаю ровно в 11:00, по пути одна остановка в Кочкоре. В салоне есть кондиционер.', status: 'PUBLISHED', createdDay: -1 },
    { id: 2, driverId: 4, from: place('Бишкек'), to: place('Ош'), day: 1, time: '06:00', offeredSeats: 5, pricePerPassenger: '1800.00', allowsParcels: false, allowsBaggage: true, comment: null, status: 'PUBLISHED', createdDay: -2 },
    { id: 3, driverId: 1, from: place('Бишкек'), to: place('Чолпон-Ата'), day: 2, time: '08:30', offeredSeats: 2, pricePerPassenger: '600.00', allowsParcels: true, allowsBaggage: false, comment: 'Могу взять небольшую посылку.', status: 'PUBLISHED', createdDay: -1 },
    { id: 4, driverId: 4, from: place('Бишкек'), to: place('Каракол'), day: 2, time: '08:30', offeredSeats: 4, pricePerPassenger: '800.00', allowsParcels: true, allowsBaggage: true, comment: null, status: 'PUBLISHED', createdDay: -1 },
    { id: 5, driverId: 6, from: place('Бишкек'), to: place('Талас'), day: 3, time: '07:00', offeredSeats: 0, pricePerPassenger: null, allowsParcels: true, allowsBaggage: false, comment: 'Еду порожняком, возьму посылки.', status: 'PUBLISHED', createdDay: 0 },
    { id: 6, driverId: 4, from: place('Ош'), to: place('Бишкек'), day: 1, time: '05:30', offeredSeats: 4, pricePerPassenger: '1700.00', allowsParcels: true, allowsBaggage: true, comment: null, status: 'PUBLISHED', createdDay: -3 },
    { id: 7, driverId: 1, from: place('Бишкек'), to: place('Кант'), day: -3, time: '09:00', offeredSeats: 3, pricePerPassenger: '150.00', allowsParcels: false, allowsBaggage: true, comment: null, status: 'COMPLETED', createdDay: -6 },
    { id: 8, driverId: 1, from: place('Бишкек'), to: place('Нарын'), day: 1, time: '17:45', offeredSeats: 1, pricePerPassenger: '650.00', allowsParcels: false, allowsBaggage: true, comment: null, status: 'PUBLISHED', createdDay: 0 }
];

export const demoCargoRequests = [
    { id: 1, clientId: 5, from: place('Бишкек, Асанбай'), to: place('Бишкек, 7 микрорайон'), day: 1, time: '17:00', vehicleType: 'PORTER', cargoType: 'Мебель и бытовая техника', weightKg: '150.000', dimensions: 'Диван 200 × 90 × 80 см, холодильник 60 × 60 × 180 см, шкаф 120 × 60 × 200 см', budget: '2000.00', comment: '4 этаж без лифта.', status: 'OPEN', createdDay: -1 },
    { id: 2, clientId: 5, from: place('Бишкек, Восток-5'), to: place('Токмок'), day: 2, time: '10:00', vehicleType: 'GAZELLE', cargoType: 'Стройматериалы', weightKg: '800.000', dimensions: 'Мешки со смесью, 40 шт. по 20 кг', budget: '3500.00', comment: null, status: 'OPEN', createdDay: 0 },
    { id: 3, clientId: 7, from: place('Ош'), to: place('Джалал-Абад'), day: 3, time: '09:00', vehicleType: 'TRUCK', cargoType: 'Фрукты в ящиках', weightKg: '4500.000', dimensions: '300 ящиков 50 × 30 × 25 см', budget: '12000.00', comment: 'Нужен закрытый кузов.', status: 'OPEN', createdDay: -2 },
    { id: 4, clientId: 7, from: place('Бишкек'), to: place('Кант'), day: -5, time: '12:00', vehicleType: 'GAZELLE', cargoType: 'Переезд офиса', weightKg: '600.000', dimensions: 'Столы и стулья', budget: '1500.00', comment: null, status: 'CANCELLED', createdDay: -8 }
];

export const demoPassengerRequests = [
    { id: 1, tripId: 1, passengerId: 5, status: 'PENDING', agreedPrice: null, createdDay: 0 },
    { id: 2, tripId: 2, passengerId: 5, status: 'CONFIRMED', agreedPrice: '1800.00', createdDay: -1 },
    { id: 3, tripId: 7, passengerId: 5, status: 'COMPLETED', agreedPrice: '150.00', createdDay: -5 },
    { id: 4, tripId: 1, passengerId: 7, status: 'CONFIRMED', agreedPrice: '700.00', createdDay: -1 }
];

export const demoParcelRequests = [
    { id: 1, tripId: 1, senderId: 7, description: 'Коробка с одеждой, около 3 кг, 40 × 30 × 20 см', price: null, status: 'WAITING_PRICE', createdDay: 0 },
    { id: 2, tripId: 3, senderId: 5, description: 'Документы, конверт А4', price: '300.00', status: 'PRICE_OFFERED', createdDay: 0 }
];

export const demoCargoOffers = [
    { id: 1, cargoRequestId: 1, driverId: 6, price: '1800.00', comment: 'Буду через 20 минут, есть ремни и покрывала.', status: 'PENDING', createdDay: 0 },
    { id: 2, cargoRequestId: 1, driverId: 3, price: '2300.00', comment: 'Приеду с двумя грузчиками, разберём шкаф на месте.', status: 'PENDING', createdDay: 0 }
];
