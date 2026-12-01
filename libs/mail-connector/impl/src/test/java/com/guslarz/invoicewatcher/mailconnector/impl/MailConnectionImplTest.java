package com.guslarz.invoicewatcher.mailconnector.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.guslarz.invoicewatcher.mailconnector.api.FolderMessage;
import com.guslarz.invoicewatcher.mailconnector.api.MailConnectionException;
import com.guslarz.invoicewatcher.mailconnector.api.MailFolderMessages;
import com.guslarz.invoicewatcher.mailconnector.api.MailMessage;
import com.guslarz.invoicewatcher.mailconnector.api.MailQuery;
import com.guslarz.invoicewatcher.mailconnector.api.ScanPosition;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.search.ReceivedDateTerm;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.function.Predicate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MailConnectionImplTest {

  private static final String FOLDER = "INBOX";
  private static final long UID_VALIDITY = 7;
  private static final ZonedDateTime START_DATE =
      ZonedDateTime.of(2026, 10, 1, 0, 0, 0, 0, ZoneId.of("UTC"));

  @Mock(extraInterfaces = UIDFolder.class)
  private Folder folder;

  @Mock
  private Store store;

  @Test
  @DisplayName(
      "ATTACHMENT-001 ATTACHMENT-005 MAIL-033: captures decoded PDF bytes inside open folder")
  void exposesDecodedAttachmentWhileFolderIsOpen() throws Exception {
    // given
    String raw =
        "Content-Type: multipart/mixed; boundary=x\r\n\r\n"
            + "--x\r\nContent-Type: text/plain\r\n\r\nbody\r\n"
            + "--x\r\nContent-Type: application/pdf\r\n"
            + "Content-Disposition: attachment; filename=private.pdf\r\n"
            + "Content-Transfer-Encoding: base64\r\n\r\ncGRm\r\n--x--\r\n";
    MimeMessage message = mimeMessage(raw);
    Store store = storeWithMessages(new TestMessage(1, Date.from(START_DATE.toInstant()), message));
    Folder folder = store.getFolder(FOLDER);
    MailConnectionImpl uut = new MailConnectionImpl(store);
    var captured = new ArrayList<String>();
    // when
    long validity =
        uut.forEachEmailMessage(
            query(null, null),
            (uidValidity, item) -> {
              try {
                verify(folder, never()).close();
                var attachment = item.message().attachmentRoot().child(1);
                assertThat(attachment.candidate()).isTrue();
                try (var input = attachment.openStream()) {
                  captured.add(new String(input.readAllBytes(), StandardCharsets.US_ASCII));
                }
                assertThat(item.message().content()).isEqualTo("body");
              } catch (Exception exception) {
                throw new AssertionError(exception);
              }
            });
    // then
    assertThat(validity).isEqualTo(UID_VALIDITY);
    assertThat(captured).containsExactly("pdf");
    verify(folder).close();
    verify(folder).open(Folder.READ_ONLY);
  }

  @Test
  @DisplayName("MAIL-020: picks up messages with a higher UID than the position, in UID order")
  void returnsMessagesAfterPositionInUidOrder() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(
                message(10, START_DATE),
                message(11, START_DATE.plusHours(1)),
                message(12, START_DATE.plusHours(2)),
                message(13, START_DATE.plusHours(3)),
                message(14, START_DATE.minusDays(5)),
                message(15, START_DATE.plusHours(5))));

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(null, new ScanPosition(UID_VALIDITY, 12)));

    // then
    assertThat(result.uidValidity()).isEqualTo(UID_VALIDITY);
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(13L, 14L, 15L);
    assertThat(result.messages())
        .extracting(message -> message.message().title())
        .containsExactly("message 13", "message 14", "message 15");
  }

  @Test
  @DisplayName("MAIL-022: an empty folder yields nothing")
  void returnsNothingForEmptyFolder() throws Exception {
    // given
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages());

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(START_DATE, new ScanPosition(UID_VALIDITY, 12)));

    // then
    assertThat(result.messages()).isEmpty();
  }

  @Test
  @DisplayName("MAIL-022: a folder whose last UID equals the position yields nothing")
  void returnsNothingWhenLastUidEqualsPosition() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(message(11, START_DATE), message(12, START_DATE.plusHours(1))));

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(null, new ScanPosition(UID_VALIDITY, 12)));

    // then
    assertThat(result.messages()).isEmpty();
  }

  @Test
  @DisplayName(
      "MAIL-022: an already scanned message returned by IMAP does not have its body read again")
  void skipsBodyOfAlreadyScannedMessage(@Mock Message fixture) throws Exception {
    // given
    TestMessage old = new TestMessage(12, Date.from(START_DATE.toInstant()), fixture);
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages(old));

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(null, new ScanPosition(UID_VALIDITY, 12)));

    // then
    assertThat(result.messages()).isEmpty();
    verify(old.message(), never()).getContent();
  }

  @Test
  @DisplayName(
      "MAIL-023: a folder without position picks up messages received at or after the start date")
  void returnsMessagesReceivedSinceStartDateWithoutPosition() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(
                message(1, START_DATE.minusDays(1)),
                message(2, START_DATE),
                message(3, START_DATE.plusDays(1))));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(START_DATE, null));

    // then
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(2L, 3L);
  }

  @Test
  @DisplayName("MAIL-023: a folder without position and start date picks up all messages")
  void returnsAllMessagesWithoutPositionAndStartDate() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(
                message(1, START_DATE.minusDays(1)), message(2, START_DATE.plusDays(1))));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(1L, 2L);
  }

  @Test
  @DisplayName(
      "MAIL-024: a changed UIDVALIDITY discards the position and scans from the start date")
  void scansFromStartDateWhenUidValidityChanged() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(
                message(1, START_DATE.minusDays(1)), message(2, START_DATE.plusDays(1))));

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(START_DATE, new ScanPosition(UID_VALIDITY - 1, 12)));

    // then
    assertThat(result.uidValidity()).isEqualTo(UID_VALIDITY);
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(2L);
  }

  @Test
  @DisplayName(
      "MAIL-030: a message without From and Date has no sender and the date the server received it")
  void readsMessageWithoutFromAndDate(@Mock Message fixture) throws Exception {
    // given
    TestMessage withoutHeaders = stubMessage(fixture, 2, START_DATE.plusHours(1));
    when(withoutHeaders.message().getFrom()).thenReturn(null);
    when(withoutHeaders.message().getSentDate()).thenReturn(null);
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(
                message(1, START_DATE), withoutHeaders, message(3, START_DATE.plusHours(2))));

    // when
    MailFolderMessages result =
        uut.getEmailMessages(query(null, new ScanPosition(UID_VALIDITY, 0)));

    // then
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(1L, 2L, 3L);
    MailMessage message = result.messages().get(1).message();
    assertThat(message.sender()).isNull();
    assertThat(message.date()).isEqualTo(START_DATE.plusHours(1));
  }

  @Test
  @DisplayName("MAIL-030: a message with an empty From header has no sender")
  void readsMessageWithEmptyFrom(@Mock Message fixture) throws Exception {
    // given
    TestMessage withoutSender = stubMessage(fixture, 1, START_DATE);
    when(withoutSender.message().getFrom()).thenReturn(new InternetAddress[0]);
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages(withoutSender));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    assertThat(result.messages())
        .extracting(message -> message.message().sender())
        .containsOnlyNulls();
  }

  @Test
  @DisplayName("MAIL-030: a message without sent and received date has no date")
  void readsMessageWithoutAnyDate(@Mock Message fixture) throws Exception {
    // given
    TestMessage withoutDates = stubMessage(fixture, 1, START_DATE);
    when(withoutDates.message().getSentDate()).thenReturn(null);
    when(withoutDates.message().getReceivedDate()).thenReturn(null);
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages(withoutDates));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    assertThat(result.messages())
        .extracting(message -> message.message().date())
        .containsOnlyNulls();
  }

  @Test
  @DisplayName(
      "MAIL-023: a message the start date search selected is kept when it has no received date")
  void keepsSearchedMessageWithoutReceivedDate(@Mock Message fixture) throws Exception {
    // given
    TestMessage withoutReceivedDate = stubMessage(fixture, 2, START_DATE.plusDays(1));
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(message(1, START_DATE.minusDays(1)), withoutReceivedDate));
    when(withoutReceivedDate.message().getReceivedDate()).thenReturn(null);

    // when
    MailFolderMessages result = uut.getEmailMessages(query(START_DATE, null));

    // then
    assertThat(result.messages()).extracting(FolderMessage::uid).containsExactly(2L);
  }

  @Test
  @DisplayName(
      "MAIL-030: a message with a supported body reads the body alongside the existing metadata")
  void readsMessageWithSupportedBody() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(storeWithMessages(textMessage(1, START_DATE, "Hello world")));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    MailMessage message = result.messages().get(0).message();
    assertThat(message.sender()).isEqualTo("sender@example.com");
    assertThat(message.title()).isEqualTo("message 1");
    assertThat(message.date()).isNotNull();
    assertThat(message.content()).isEqualTo("Hello world");
    assertThat(message.contentType()).isEqualTo("text/plain");
  }

  @Test
  @DisplayName("MAIL-031: multipart alternatives prefer HTML over plain text")
  void multipartAlternativePrefersHtml() throws Exception {
    // given
    String raw =
        "Content-Type: multipart/alternative; boundary=x\r\n\r\n"
            + "--x\r\nContent-Type: text/plain\r\n\r\nplain\r\n"
            + "--x\r\nContent-Type: text/html\r\n\r\n<p>html</p>\r\n--x--\r\n";
    TestMessage message = new TestMessage(1, Date.from(START_DATE.toInstant()), mimeMessage(raw));
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages(message));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    MailMessage msg = result.messages().get(0).message();
    assertThat(msg.content()).isEqualTo("<p>html</p>");
    assertThat(msg.contentType()).isEqualTo("text/html");
  }

  @Test
  @DisplayName("MAIL-032: when no supported body exists, content and contentType are both null")
  void noSupportedBodyGivesNulls() throws Exception {
    // given
    MailConnectionImpl uut = new MailConnectionImpl(storeWithMessages(message(1, START_DATE)));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    MailMessage msg = result.messages().get(0).message();
    assertThat(msg.content()).isNull();
    assertThat(msg.contentType()).isNull();
  }

  @Test
  @DisplayName("MAIL-032: an empty supported body remains an empty string with its media type")
  void emptySupportedBodyPreserved() throws Exception {
    // given
    MailConnectionImpl uut =
        new MailConnectionImpl(storeWithMessages(textMessage(1, START_DATE, "")));

    // when
    MailFolderMessages result = uut.getEmailMessages(query(null, null));

    // then
    MailMessage msg = result.messages().get(0).message();
    assertThat(msg.content()).isEmpty();
    assertThat(msg.contentType()).isEqualTo("text/plain");
  }

  private static MailQuery query(ZonedDateTime startDate, ScanPosition position) {
    return MailQuery.builder().folder(FOLDER).startDate(startDate).position(position).build();
  }

  /**
   * Store with a single UID folder holding the given messages in the order the server received
   * them. Like IMAP, a UID range {@code n:*} returns the last message when no message has a UID of
   * at least n, and a received-date search matches by day.
   */
  private Store storeWithMessages(TestMessage... messages) throws Exception {
    List<TestMessage> all = List.of(messages);
    UIDFolder uidFolder = (UIDFolder) folder;
    when(uidFolder.getUIDValidity()).thenReturn(UID_VALIDITY);
    lenient().when(uidFolder.getUID(any(Message.class)))
        .thenAnswer(invocation ->
            all.stream()
                .filter(message -> message.message() == invocation.getArgument(0))
                .findFirst()
                .orElseThrow()
                .uid());
    lenient().when(uidFolder.getMessagesByUID(anyLong(), eq(UIDFolder.LASTUID)))
        .thenAnswer(invocation -> {
          long start = invocation.getArgument(0);
          List<TestMessage> range = select(all, message -> message.uid() >= start);
          return toArray(range.isEmpty() && !all.isEmpty() ? List.of(all.getLast()) : range);
        });
    lenient().when(folder.getMessages()).thenReturn(toArray(all));
    lenient().when(folder.search(any(ReceivedDateTerm.class)))
        .thenAnswer(invocation -> {
          ReceivedDateTerm term = invocation.getArgument(0);
          Date day =
              Date.from(
                  term.getDate()
                      .toInstant()
                      .atZone(ZoneId.of("UTC"))
                      .toLocalDate()
                      .atStartOfDay(ZoneId.of("UTC"))
                      .toInstant());
          return toArray(select(all, message -> !message.receivedDate().before(day)));
        });
    when(store.getFolder(FOLDER)).thenReturn(folder);
    return store;
  }

  private static List<TestMessage> select(
      List<TestMessage> messages, Predicate<TestMessage> predicate) {
    return messages.stream().filter(predicate).toList();
  }

  private static Message[] toArray(List<TestMessage> messages) {
    return messages.stream().map(TestMessage::message).toArray(Message[]::new);
  }

  private static MimeMessage mimeMessage(String raw) throws Exception {
    return new MimeMessage(
        Session.getInstance(new Properties()),
        new ByteArrayInputStream(raw.getBytes(StandardCharsets.US_ASCII)));
  }

  private static TestMessage message(long uid, ZonedDateTime date) throws Exception {
    return textMessage(uid, date, null);
  }

  private static TestMessage textMessage(long uid, ZonedDateTime date, String content)
      throws Exception {
    Date received = Date.from(date.toInstant());
    MimeMessage message = new MimeMessage(Session.getInstance(new Properties())) {
      @Override
      public Date getReceivedDate() {
        return Date.from(date.toInstant());
      }
    };
    message.setSentDate(received);
    message.setSubject("message " + uid);
    message.setFrom(new InternetAddress("sender@example.com"));
    if (content == null) {
      message.setContent("", "application/octet-stream");
    } else {
      message.setText(content);
    }
    message.saveChanges();
    return new TestMessage(uid, received, message);
  }

  private static TestMessage stubMessage(Message message, long uid, ZonedDateTime date)
      throws Exception {
    Date received = Date.from(date.toInstant());
    lenient().when(message.getReceivedDate()).thenReturn(received);
    lenient().when(message.getSentDate()).thenReturn(received);
    lenient().when(message.getSubject()).thenReturn("message " + uid);
    lenient().when(message.getFrom())
        .thenReturn(new InternetAddress[] {new InternetAddress("sender@example.com")});
    return new TestMessage(uid, received, message);
  }

  @Test
  @DisplayName(
      "MAIL-032: a body reading failure fails the folder scan instead of returning incomplete"
          + " messages")
  void failsFolderWhenBodyCannotBeRead(@Mock Message fixture) throws Exception {
    // given
    TestMessage broken = stubMessage(fixture, 2, START_DATE);
    lenient().when(fixture.isMimeType("text/plain")).thenReturn(true);
    IOException failure = new IOException("Cannot read body");
    when(broken.message().getContent()).thenThrow(failure);
    MailConnectionImpl uut =
        new MailConnectionImpl(storeWithMessages(message(1, START_DATE), broken));

    // when
    Throwable thrown = catchThrowable(() -> uut.getEmailMessages(query(null, null)));

    // then
    assertThat(thrown).isInstanceOf(MailConnectionException.class).hasCause(failure);
  }

  @Test
  @DisplayName("MAIL-032: a charset decoding failure fails the folder scan")
  void failsFolderWhenBodyCannotBeDecoded() throws Exception {
    // given
    String raw = "Content-Type: text/plain; charset=no-such-charset\r\n\r\nbody";
    MimeMessage message = mimeMessage(raw);
    MailConnectionImpl uut =
        new MailConnectionImpl(
            storeWithMessages(new TestMessage(1, Date.from(START_DATE.toInstant()), message)));

    // when
    Throwable thrown = catchThrowable(() -> uut.getEmailMessages(query(null, null)));

    // then
    assertThat(thrown)
        .isInstanceOf(MailConnectionException.class)
        .hasCauseInstanceOf(UnsupportedEncodingException.class);
  }

  private record TestMessage(long uid, Date receivedDate, Message message) {}
}
