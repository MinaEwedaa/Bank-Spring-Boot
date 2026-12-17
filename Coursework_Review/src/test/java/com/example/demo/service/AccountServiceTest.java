package com.example.demo.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.demo.model.Account;
import com.example.demo.model.Transaction;
import com.example.demo.repository.AccountRepository;
import com.example.demo.repository.TransactionRepository;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private AccountService accountService;

    private Account sender;
    private Account recipient;

    @BeforeEach
    void setUp() {
        sender = new Account();
        sender.setId(1L);
        sender.setUsername("qa_alex");
        sender.setPassword("encoded-password");
        sender.setBalance(new BigDecimal("500.00"));
        sender.setTransaction(new ArrayList<>());

        recipient = new Account();
        recipient.setId(2L);
        recipient.setUsername("qa_sam");
        recipient.setPassword("encoded-password");
        recipient.setBalance(new BigDecimal("200.00"));
        recipient.setTransaction(new ArrayList<>());
    }

    // REQ-01 / AC-01A and REQ-08 / AC-08A
    @Test
    void registerNewAccount_storesEncodedPasswordAndZeroBalance() {
        when(accountRepository.findByUsername("new_user")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("mock-input")).thenReturn("encoded-mock-input");
        when(accountRepository.save(any(Account.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Account result = accountService.registerAccount("new_user", "mock-input");

        assertEquals("new_user", result.getUsername());
        assertEquals("encoded-mock-input", result.getPassword());
        assertNotEquals("mock-input", result.getPassword());
        assertEquals(0, result.getBalance().compareTo(BigDecimal.ZERO));
        verify(accountRepository).save(result);
    }

    // REQ-01 / AC-01B
    @Test
    void registerDuplicateUsername_isRejectedWithoutSaving() {
        when(accountRepository.findByUsername("qa_alex")).thenReturn(Optional.of(sender));

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> accountService.registerAccount("qa_alex", "another-password"));

        assertEquals("Username already exists.", exception.getMessage());
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
        verifyNoInteractions(passwordEncoder);
    }

    // REQ-04 / AC-04A
    @Test
    void depositPositiveAmount_increasesBalanceAndSavesOneDepositTransaction() {
        accountService.deposit(sender, new BigDecimal("100.00"));

        assertMoney("600.00", sender.getBalance());
        verify(accountRepository).save(sender);
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(1)).save(captor.capture());
        assertEquals("Deposit", captor.getValue().getType());
        assertMoney("100.00", captor.getValue().getAmount());
        assertSame(sender, captor.getValue().getAccount());
    }

    // REQ-04 / AC-04B and AC-04C. Expected to expose missing validation in the current service.
    @Test
    void depositNegativeOrZeroAmount_isRejectedWithoutBalanceOrHistoryChange() {
        for (String value : List.of("-100.00", "0.00")) {
            sender.setBalance(new BigDecimal("500.00"));
            sender.setTransaction(new ArrayList<>());
            BigDecimal before = sender.getBalance();

            assertThrows(RuntimeException.class,
                    () -> accountService.deposit(sender, new BigDecimal(value)),
                    "Deposit amount " + value + " should be rejected");

            assertMoney(before.toPlainString(), sender.getBalance());
            verify(accountRepository, never()).save(any(Account.class));
            verifyNoInteractions(transactionRepository);
        }
    }

    // REQ-05 / AC-05A; this is the true branch of the withdraw decision (balance >= amount).
    @Test
    void withdrawValidAmount_reducesBalanceAndSavesWithdrawTransaction() {
        accountService.withdraw(sender, new BigDecimal("100.00"));

        assertMoney("400.00", sender.getBalance());
        verify(accountRepository).save(sender);
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(captor.capture());
        assertEquals("Withdraw", captor.getValue().getType());
        assertMoney("100.00", captor.getValue().getAmount());
        assertSame(sender, captor.getValue().getAccount());
    }

    // REQ-05 / AC-05A; exact balance is the boundary of the successful path.
    @Test
    void withdrawExactBalance_leavesZeroAndRecordsTransaction() {
        accountService.withdraw(sender, new BigDecimal("500.00"));

        assertMoney("0.00", sender.getBalance());
        verify(accountRepository).save(sender);
        verify(transactionRepository).save(any(Transaction.class));
    }

    // REQ-05 / AC-05B; this is the insufficient-funds path P1 in the CFG.
    @Test
    void withdrawMoreThanBalance_isRejectedWithoutSavingOrRecording() {
        BigDecimal before = sender.getBalance();

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> accountService.withdraw(sender, new BigDecimal("600.00")));

        assertEquals("Insufficient Balance", exception.getMessage());
        assertEquals(0, sender.getBalance().compareTo(before));
        verifyNoInteractions(accountRepository, transactionRepository);
    }

    // REQ-05 / AC-05C. Expected to expose missing validation in the current service.
    @Test
    void withdrawNegativeOrZeroAmount_isRejectedWithoutBalanceOrHistoryChange() {
        for (String value : List.of("-100.00", "0.00")) {
            sender.setBalance(new BigDecimal("500.00"));
            sender.setTransaction(new ArrayList<>());
            BigDecimal before = sender.getBalance();

            assertThrows(RuntimeException.class,
                    () -> accountService.withdraw(sender, new BigDecimal(value)),
                    "Withdrawal amount " + value + " should be rejected");

            assertEquals(0, sender.getBalance().compareTo(before));
            verify(accountRepository, never()).save(any(Account.class));
            verifyNoInteractions(transactionRepository);
        }
    }

    // REQ-06 / AC-06A
    @Test
    void transferValidAmount_updatesBothBalancesAndRecordsBothTransactions() {
        when(accountRepository.findByUsername("qa_sam")).thenReturn(Optional.of(recipient));

        accountService.transferAmount(sender, "qa_sam", new BigDecimal("100.00"));

        assertMoney("400.00", sender.getBalance());
        assertMoney("300.00", recipient.getBalance());
        verify(accountRepository).save(sender);
        verify(accountRepository).save(recipient);
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository, times(2)).save(captor.capture());
        List<Transaction> saved = captor.getAllValues();
        assertEquals("Transfer Out To qa_sam", saved.get(0).getType());
        assertEquals("Transfer In From qa_alex", saved.get(1).getType());
        assertMoney("100.00", saved.get(0).getAmount());
        assertMoney("100.00", saved.get(1).getAmount());
        assertSame(sender, saved.get(0).getAccount());
        assertSame(recipient, saved.get(1).getAccount());
    }

    // REQ-06 / AC-06B and AC-06D. Both rejected paths must preserve balances and history.
    @Test
    void rejectedTransfers_insufficientFundsAndMissingRecipient_doNotSaveAnything() {
        BigDecimal senderBefore = sender.getBalance();
        BigDecimal recipientBefore = recipient.getBalance();

        assertThrows(RuntimeException.class,
                () -> accountService.transferAmount(sender, "qa_sam", new BigDecimal("600.00")));
        assertEquals(0, sender.getBalance().compareTo(senderBefore));
        assertEquals(0, recipient.getBalance().compareTo(recipientBefore));
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);

        when(accountRepository.findByUsername("missing_user")).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class,
                () -> accountService.transferAmount(sender, "missing_user", new BigDecimal("100.00")));
        assertEquals(0, sender.getBalance().compareTo(senderBefore));
        assertEquals(0, recipient.getBalance().compareTo(recipientBefore));
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionRepository);
    }

    private void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
