package kg.attractor.sapargo.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/** One set of name examples for registration, profile and delivery recipients. */
class AccountRulesTest {
    @ParameterizedTest
    @ValueSource(strings = {"Айгүл", "Анна", "John", "Анна-Мария", "Анна\u2011Мария", "O’Connor", "O'Connor",
            "Айгүл Асанова", "Айгүл  Асанова", "Хосе\u0301"})
    void acceptsKyrgyzRussianAndLatinNames(String name) {
        assertTrue(AccountRules.isValidName(name));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Айгүл2", "Анна@Мария", "O’", "Анна--Мария", "-Анна", "Анна -Мария", "Анна- Мария",
            "\u0301Анна", "Анна\tМария", "", " Анна"})
    void rejectsDigitsSymbolsAndBrokenSeparators(String name) {
        assertFalse(AccountRules.isValidName(name));
    }

    @Test
    void trimsOnlyOuterWhitespace() {
        assertEquals("Айгүл  Асанова", AccountRules.normalizeName(" \u00a0\uFEFFАйгүл  Асанова\t \u2003"));
        assertEquals("", AccountRules.normalizeName(" \u00a0 "));
        assertNull(AccountRules.normalizeName(null));
    }
}
