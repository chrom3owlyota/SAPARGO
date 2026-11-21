package kg.attractor.sapargo;
import kg.attractor.sapargo.dto.PromotionResponse;
import kg.attractor.sapargo.exception.ApiException;
import kg.attractor.sapargo.models.*;
import kg.attractor.sapargo.models.enums.*;
import kg.attractor.sapargo.repository.*;
import kg.attractor.sapargo.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PromotionBalanceServiceTest {
    private final DriverBalanceRepository balances=mock(DriverBalanceRepository.class);
    private final BalanceOperationRepository operations=mock(BalanceOperationRepository.class);
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);
    private final CommissionService commissions=mock(CommissionService.class);
    private final DriverBalanceService service=new DriverBalanceService(balances,operations,commissions,jdbc);
    private final UUID ownerId=UUID.randomUUID(), request=UUID.randomUUID();
    private User user(boolean driver) {User user=new User();user.setId(ownerId);Role role=new Role();role.setRoleName(driver?RoleName.DRIVER:RoleName.CLIENT);role.setId(UUID.randomUUID());user.addRole(role);return user;}
    private PromotionResponse promotion() {return new PromotionResponse(UUID.randomUUID(),ListingType.RIDE_REQUEST,UUID.randomUUID(),"Owner",PromotionKind.BOOST,new BigDecimal("100.00"),"AWAITING_PAYMENT",null,null,null,null,null,null,null,ownerId,null,null,null,null,null,null);}
    @Test void chargesOneHundredFromOneThousandAndLinksTheService() {
        var promotion=promotion();when(jdbc.queryForObject("select amount from driver_balances where driver_id = ? for update",BigDecimal.class,ownerId)).thenReturn(new BigDecimal("1000.00"));
        when(operations.saveAndFlush(any())).thenAnswer(call->call.getArgument(0));
        var result=service.payPromotion(user(true),promotion,request);
        assertEquals(new BigDecimal("-100.00"),result.getAmount());assertEquals(new BigDecimal("900.00"),result.getBalanceAfter());
        assertEquals(BalanceOperationType.SERVICE_PAYMENT,result.getType());assertEquals(promotion.id(),result.getPromotionId());
        assertEquals(promotion.kind(),result.getServiceKind());assertEquals(promotion.listingType(),result.getListingType());assertEquals(promotion.listingId(),result.getListingId());
        assertEquals(request,result.getRequestId());assertNull(result.getCreatedBy());verifyNoInteractions(commissions);
        verify(jdbc).update("update driver_balances set amount = ? where driver_id = ?",new BigDecimal("900.00"),ownerId);
    }
    @Test void insufficientOrNegativeBalanceDoesNotWriteAnything() {
        for (String amount:List.of("99.99","0.00","-100.00")) {
            when(jdbc.queryForObject("select amount from driver_balances where driver_id = ? for update",BigDecimal.class,ownerId)).thenReturn(new BigDecimal(amount));
            assertEquals("promotion_insufficient_balance",assertThrows(ApiException.class,()->service.payPromotion(user(true),promotion(),request)).getCode());
        }
        verifyNoInteractions(operations,commissions);verify(jdbc,never()).update(anyString(),any(),any());
    }
    @Test void clientCannotCreateOrReadADriverBalanceThroughPayment() {
        assertThrows(ApiException.class,()->service.payPromotion(user(false),promotion(),request));
        verifyNoInteractions(balances,operations,jdbc,commissions);
    }
}
