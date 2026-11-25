package kg.attractor.sapargo.service.impl;

import jakarta.persistence.Entity;
import kg.attractor.sapargo.models.FreeTransport;
import kg.attractor.sapargo.models.enums.VehicleType;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SearchRepositoryQueryTest {
    @Test void filteredQueriesAndFreeTransportCriteriaCompileWithoutADatabase() throws Exception {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.connection.provider_class", "org.hibernate.engine.jdbc.connections.internal.UserSuppliedConnectionProviderImpl")
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try {
            var sources = new MetadataSources(registry);
            var scanner = new ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
            for (var bean : scanner.findCandidateComponents("kg.attractor.sapargo.models")) {
                sources.addAnnotatedClass(Class.forName(bean.getBeanClassName()));
            }
            try (var factory = (SessionFactoryImplementor) sources.buildMetadata().buildSessionFactory()) {
                int checked = 0;
                for (var repository : new Class<?>[]{TripRepository.class, RideRequestRepository.class,
                        ParcelOrderRepository.class, CargoRequestRepository.class}) {
                    for (var method : repository.getDeclaredMethods()) {
                        var query = method.getAnnotation(Query.class);
                        if (!method.getName().equals("search") || query == null) continue;
                        assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.value(), null), repository.getSimpleName());
                        checked++;
                        if (!query.countQuery().isBlank()) {
                            assertDoesNotThrow(() -> factory.getQueryEngine().getHqlTranslator().translate(query.countQuery(), Long.class));
                            checked++;
                        }
                    }
                }
                assertTrue(checked >= 5);

                var transports = mock(FreeTransportRepository.class);
                when(transports.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
                var service = new FreeTransportServiceImpl(transports, mock(VehicleService.class),
                        mock(UserService.class), mock(FreeTransportRequestRepository.class), mock(RestrictionService.class), Clock.systemUTC());
                service.search(null, null, null, null, null, VehicleType.MINIVAN, 3, new BigDecimal("500.25"), 0, 20);
                @SuppressWarnings("unchecked")
                ArgumentCaptor<Specification<FreeTransport>> capture = ArgumentCaptor.forClass(Specification.class);
                verify(transports).findAll(capture.capture(), any(Pageable.class));
                try (var em = factory.createEntityManager()) {
                    var cb = em.getCriteriaBuilder();
                    var criteria = cb.createQuery(FreeTransport.class);
                    var root = criteria.from(FreeTransport.class);
                    criteria.select(root).where(capture.getValue().toPredicate(root, criteria, cb));
                    assertDoesNotThrow(() -> em.createQuery(criteria));
                }
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
