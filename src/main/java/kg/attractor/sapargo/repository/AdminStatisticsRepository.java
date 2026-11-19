package kg.attractor.sapargo.repository;

import kg.attractor.sapargo.service.StatisticsPeriod;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Repository
public class AdminStatisticsRepository {
    private final NamedParameterJdbcTemplate jdbc;
    public AdminStatisticsRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }
    private static final String DATA = """
            with requests as (
                select 'PASSENGER' as type, q.id, q.status, q.created_at, q.updated_at,
                    coalesce(q.agreed_price,(select price_per_passenger from trips where id=q.trip_id)) as price
                from passenger_requests q
                union all
                select 'PARCEL' as type, q.id, q.status, q.created_at, q.updated_at,
                    q.price as price
                from parcel_requests q
                union all
                select case when q.request_type='ANIMALS' then 'ANIMALS' else 'CARGO' end as type, q.id, q.status, q.created_at, q.updated_at,
                    (select price from cargo_offers where cargo_request_id=q.id and status='ACCEPTED' order by created_at desc, id limit 1) as price
                from cargo_requests q
                union all
                select 'PARCEL_ORDER' as type, q.id, q.status, q.created_at, q.updated_at,
                    (select price from parcel_offers where parcel_order_id=q.id and status='ACCEPTED' order by created_at desc, id limit 1) as price
                from parcel_orders q
                union all
                select 'RIDE' as type, q.id, q.status, q.created_at, q.updated_at,
                    (select price*q.passengers from ride_offers where ride_request_id=q.id and status='ACCEPTED' order by created_at desc, id limit 1) as price
                from ride_requests q
                union all
                select 'FREE_TRANSPORT' as type, q.id, q.status, q.created_at, q.updated_at,
                    coalesce(q.agreed_price,(select case when price_unit='PER_TRIP' then price else null end from free_transports where id=q.free_transport_id)) as price
                from free_transport_requests q
), orders as (
 select q.*, coalesce(b.order_amount,q.price,0) as final_price,
 coalesce((select min(h.changed_at) from status_history h where h.entity_id=q.id
 and h.entity_type=case q.type when 'PASSENGER' then 'PASSENGER_REQUEST' when 'PARCEL' then 'PARCEL_REQUEST'
 when 'CARGO' then 'CARGO_REQUEST' when 'ANIMALS' then 'CARGO_REQUEST' when 'PARCEL_ORDER' then 'PARCEL_ORDER'
 when 'RIDE' then 'RIDE_REQUEST' else 'FREE_TRANSPORT_REQUEST' end and h.status='COMPLETED'),b.created_at,q.updated_at) as completed_at,
 coalesce((select max(h.changed_at) from status_history h where h.entity_id=q.id
 and h.entity_type=case q.type when 'PASSENGER' then 'PASSENGER_REQUEST' when 'PARCEL' then 'PARCEL_REQUEST'
 when 'CARGO' then 'CARGO_REQUEST' when 'ANIMALS' then 'CARGO_REQUEST' when 'PARCEL_ORDER' then 'PARCEL_ORDER'
 when 'RIDE' then 'RIDE_REQUEST' else 'FREE_TRANSPORT_REQUEST' end and h.status='CANCELLED'),q.updated_at) as cancelled_at
 from requests q left join balance_operations b on b.order_type=q.type and b.order_id=q.id and b.type='COMMISSION'
), commissions as (
 select b.* from balance_operations b join requests q on q.type=b.order_type and q.id=b.order_id
 where b.type='COMMISSION' and q.status='COMPLETED'
)
""";
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String,Object> read(StatisticsPeriod period) {
        var p = new MapSqlParameterSource("from",period.from()).addValue("to",period.to()).addValue("allTime",period.allTime());
        var result = new LinkedHashMap<String,Object>();
        result.put("from",period.from()); result.put("to",period.to()); result.put("currency","KGS");
        result.put("metrics",jdbc.queryForMap(DATA + """
          select
          (select count(*) from users where created_at>=:from and created_at<:to) as users,
          (select count(*) from users u where u.created_at>=:from and u.created_at<:to and exists
            (select 1 from user_roles ur join roles r on r.id=ur.role_id where ur.user_id=u.id and r.role_name='DRIVER')) as drivers,
          (select count(*) from vehicles where created_at>=:from and created_at<:to) as vehicles,
          count(*) filter(where created_at>=:from and created_at<:to) as created,
          count(*) filter(where status='COMPLETED' and completed_at>=:from and completed_at<:to) as completed,
          count(*) filter(where status='CANCELLED' and cancelled_at>=:from and cancelled_at<:to) as cancelled,
          coalesce(sum(final_price) filter(where status='COMPLETED' and completed_at>=:from and completed_at<:to),0) as turnover,
          (select coalesce(-sum(amount),0) from commissions where created_at>=:from and created_at<:to) as commissions
          from orders
          """,p));
        result.put("types",jdbc.queryForList(DATA + """
          select case when type in ('PASSENGER','RIDE') then 'PASSENGER'
            when type in ('PARCEL','PARCEL_ORDER') then 'PARCEL' else 'CARGO' end as type, count(*) as count
          from orders where created_at>=:from and created_at<:to group by 1 order by 1
          """,p));
        result.put("daily",jdbc.queryForList(DATA + """
          , events(day, metric, value) as (
            select (created_at at time zone 'Asia/Bishkek')::date, 'created', 1::numeric
              from orders where created_at>=:from and created_at<:to
            union all
            select (completed_at at time zone 'Asia/Bishkek')::date, v.metric, v.value
              from orders cross join lateral (values ('completed',1),('turnover',final_price)) v(metric,value)
              where status='COMPLETED' and completed_at>=:from and completed_at<:to
            union all
            select (cancelled_at at time zone 'Asia/Bishkek')::date, 'cancelled', 1 from orders
              where status='CANCELLED' and cancelled_at>=:from and cancelled_at<:to
            union all
            select (created_at at time zone 'Asia/Bishkek')::date, 'commission', -amount from commissions
              where created_at>=:from and created_at<:to
            union all
            select (u.created_at at time zone 'Asia/Bishkek')::date, 'users', 1 from users u
              where u.created_at>=:from and u.created_at<:to
            union all
            select (u.created_at at time zone 'Asia/Bishkek')::date, 'drivers', 1 from users u
              where u.created_at>=:from and u.created_at<:to and exists
              (select 1 from user_roles ur join roles r on r.id=ur.role_id where ur.user_id=u.id and r.role_name='DRIVER')
            union all
            select (created_at at time zone 'Asia/Bishkek')::date, 'vehicles', 1 from vehicles
              where created_at>=:from and created_at<:to
          ), days as (
            select generate_series(case when :allTime then coalesce((select min(day) from events),(cast(:to as timestamptz) at time zone 'Asia/Bishkek')::date)
              else (cast(:from as timestamptz) at time zone 'Asia/Bishkek')::date end,
              (cast(:to as timestamptz) at time zone 'Asia/Bishkek')::date-1,interval '1 day')::date as day
          ) select to_char(d.day, 'YYYY-MM-DD') as day,
              coalesce(sum(e.value) filter (where e.metric='created'),0) as created,
              coalesce(sum(e.value) filter (where e.metric='completed'),0) as completed,
              coalesce(sum(e.value) filter (where e.metric='commission'),0) as commission,
              coalesce(sum(e.value) filter (where e.metric='users'),0) as users,
              coalesce(sum(e.value) filter (where e.metric='drivers'),0) as drivers,
              coalesce(sum(e.value) filter (where e.metric='vehicles'),0) as vehicles,
              coalesce(sum(e.value) filter (where e.metric='cancelled'),0) as cancelled,
              coalesce(sum(e.value) filter (where e.metric='turnover'),0) as turnover
              from days d left join events e on e.day=d.day
              where exists(select 1 from events) group by d.day order by d.day
          """,p));
        return result;
    }
}
