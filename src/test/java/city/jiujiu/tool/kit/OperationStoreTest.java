package city.jiujiu.tool.kit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
class OperationStoreTest {
 @TempDir Path temp;String url;OperationStore store;
 @BeforeEach void setup() throws Exception {
    Class.forName("org.sqlite.JDBC");url="jdbc:sqlite:"+temp.resolve("test.db");store=new OperationStore("test_",() -> DriverManager.getConnection(url));store.initialize();
    try(var c=store.connection();var s=c.createStatement()) {
        s.executeUpdate("CREATE TABLE test_player(player TEXT,kitname TEXT,data TEXT,time INTEGER,UNIQUE(player,kitname))");
        s.executeUpdate("CREATE TABLE test_maildata(player TEXT,kitname TEXT,num INTEGER NOT NULL,UNIQUE(player,kitname))");
        s.executeUpdate("CREATE TABLE test_cdk(cdk TEXT PRIMARY KEY,kits TEXT,status TEXT)");
    }
 }
 void sql(String sql) throws Exception {try(var c=store.connection();var s=c.createStatement()) {s.executeUpdate(sql);}}
 int number(String sql) throws Exception {try(var c=store.connection();var s=c.createStatement();var r=s.executeQuery(sql)) {return r.next() ? r.getInt(1) : 0;}}
 private final java.time.Instant oldEnd = java.time.Instant.parse("2026-12-10T16:00:00Z");
 private final java.time.Instant start = java.time.Instant.parse("2026-12-23T14:12:34.567Z");

 private void compensationFixture() throws Exception {
    sql("CREATE TABLE test_kit(kitname TEXT PRIMARY KEY,config TEXT NOT NULL)");
    var yaml = new org.bukkit.configuration.file.YamlConfiguration();
    var section = yaml.createSection(Compensation.ID);
    section.set("ClaimUntil", oldEnd.toString());
    section.set("Times", 1);
    section.set("AuditIP", true);
    section.set("Item", List.of("edited reward", "second reward"));
    try (var c = store.connection(); var p = c.prepareStatement("INSERT INTO test_kit VALUES(?,?)")) {
        p.setString(1, Compensation.ID);
        p.setString(2, yaml.saveToString());
        p.executeUpdate();
    }
    sql("INSERT INTO test_player VALUES ('Alice','Maintenance20261208','false',0),('Alice','other','false',0)");
    sql("INSERT INTO test_claim_audit VALUES ('old','Maintenance20261208','alice','Alice','ip',1,'claimed')," +
        "('disputed','Maintenance20261208','bob','Bob','ip',1,'review'),('pending','Maintenance20261208','eve','Eve','ip',1,'attempt')," +
        "('elsewhere','other','alice','Alice','ip',1,'claimed')");
 }

 @Test void reopenResetsOnlyThisKitAndRetainsEditedItemsAcrossRestart() throws Exception {
    compensationFixture();
    var end = store.reopenCompensation(oldEnd, start);
    assertEquals(start.plusSeconds(259200), end);
    assertFalse(ClaimWindow.expired(end, end.minusNanos(1)));
    assertTrue(ClaimWindow.expired(end, end));
    var afterRestart = new OperationStore("test_", () -> DriverManager.getConnection(url));
    var stored = new org.bukkit.configuration.file.YamlConfiguration();
    try (var c = afterRestart.connection(); var s = c.createStatement(); var r = s.executeQuery("SELECT config FROM test_kit")) {
        assertTrue(r.next());
        stored.loadFromString(r.getString(1));
    }
    var section = stored.getConfigurationSection(Compensation.ID);
    assertEquals(end, ClaimWindow.parse(section.getString("ClaimUntil")));
    assertEquals(List.of("edited reward", "second reward"), section.getStringList("Item"));
    assertEquals(new PlayerSnapshot.Claim("true",1), afterRestart.read("Alice").claims.get(Compensation.ID));
    assertEquals(new PlayerSnapshot.Claim("false",0), afterRestart.read("Alice").claims.get("other"));
    assertEquals(1, number("SELECT COUNT(*) FROM test_claim_audit WHERE kit='other' AND status='claimed'"));
    assertEquals(2, number("SELECT COUNT(*) FROM test_claim_audit WHERE status IN ('review','attempt')"));
    new cn.wekyjay.www.wkkit.kit.Kit(Compensation.ID,"Gift","CHEST",null,section);
    try {
        var first = afterRestart.prepare("Alice","claim:" + Compensation.ID,"alice","ip");
        assertEquals(1,first.state().claims.get(Compensation.ID).times());
        var snapshots = new PlayerSnapshot();
        snapshots.install(first.state());
        snapshots.setKitToFile("Alice",Compensation.ID,"false",0);
        afterRestart.finish(first,first.state().changes(),true);
        assertThrows(SQLException.class, () -> afterRestart.reopenCompensation(oldEnd,start.plusSeconds(10)));
        var repeat = afterRestart.prepare("Renamed","claim:" + Compensation.ID,"alice","ip");
        assertEquals(0,repeat.state().claims.get(Compensation.ID).times());
        afterRestart.finish(repeat,repeat.state().changes(),true);
        var review = afterRestart.prepare("RenamedBob","view","bob","ip");
        assertEquals(0,review.state().claims.get(Compensation.ID).times());
        afterRestart.finish(review,review.state().changes(),true);
        assertEquals(end.plusSeconds(60),afterRestart.reopenCompensation(end,start.plusSeconds(60)));
        assertEquals(1,afterRestart.read("Alice").claims.get(Compensation.ID).times());
        assertEquals(2,number("SELECT COUNT(*) FROM test_claim_audit WHERE status='previous_claim'"));
    } finally {
        cn.wekyjay.www.wkkit.kit.Kit.getKits().removeIf(k -> k.getKitname().equals(Compensation.ID));
    }
 }

 @Test void failedReopenRollsBackAllThreeWritesAndCanRetry() throws Exception {
    compensationFixture();
    sql("CREATE TRIGGER fail_refresh BEFORE UPDATE ON test_claim_audit BEGIN SELECT RAISE(ABORT,'failed'); END");
    assertThrows(SQLException.class, () -> store.reopenCompensation(oldEnd,start));
    assertEquals(0,store.read("Alice").claims.get(Compensation.ID).times());
    assertEquals(1,number("SELECT COUNT(*) FROM test_claim_audit WHERE receipt='old' AND status='claimed'"));
    sql("DROP TRIGGER fail_refresh");
    assertEquals(start.plusSeconds(259200),store.reopenCompensation(oldEnd,start));
 }

 @Test void snapshotTimestampPreservesRemainingTimes() throws Exception {
    sql("INSERT INTO test_player VALUES ('Alice','daily','true',2)");var op=store.prepare("Alice","get");var data=new PlayerSnapshot();data.install(op.state());data.setKitData("Alice","daily","2030-01-01 00:00:00");store.finish(op,op.state().changes(),true);
    assertEquals(2,number("SELECT time FROM test_player WHERE player='Alice'"));
 }
 @Test void creditDuringClaimUsesDeltaAndFinishIsIdempotent() throws Exception {
    sql("INSERT INTO test_maildata VALUES ('Alice','kit',10)");var op=store.prepare("Alice","mail");var data=new PlayerSnapshot();data.install(op.state());data.setMailNum("Alice","kit",7);
    try(var c=store.connection()) {MailTransactions.add(c,"test_",true,"Alice","kit",5);}
    var changes=op.state().changes();store.finish(op,changes,true);store.finish(op,changes,true);
    assertEquals(12,number("SELECT num FROM test_maildata"));assertTrue(store.pending().isEmpty());
 }
 @Test void failureAndRestartNeverAutomaticallyReissue() throws Exception {
    var op=store.prepare("Alice","get");store.finish(op,new PlayerSnapshot.Changes("Alice",Map.of("kit",new PlayerSnapshot.Claim("false",0)),Map.of()),false);
    var reopened=new OperationStore("test_",() -> DriverManager.getConnection(url));assertEquals(1,reopened.pending().size());assertThrows(OperationStore.PendingOperation.class,() -> reopened.prepare("Alice","retry"));
    assertEquals(List.of("Alice | "+op.receipt()+" | review | get"),reopened.pending());
    assertFalse(reopened.resolve("Alice",UUID.randomUUID().toString()));assertTrue(reopened.resolve("Alice",op.receipt()));assertEquals(0,number("SELECT time FROM test_player"));
 }
 @Test void concurrentPrepareDoesNotReplaceExistingReceipt() throws Exception {
    var start=new CountDownLatch(1);
    Callable<OperationStore.Prepared> begin=() -> {
      start.await();
      try {return store.prepare("Alice","claim");}
      catch(OperationStore.PendingOperation blocked) {return null;}
    };
    try(var pool=Executors.newFixedThreadPool(2)) {
      var a=pool.submit(begin);var b=pool.submit(begin);start.countDown();
      var first=a.get(5,TimeUnit.SECONDS);var second=b.get(5,TimeUnit.SECONDS);
      assertTrue((first==null)!=(second==null));
      var winner=first!=null ? first : second;
      assertEquals(List.of("Alice | "+winner.receipt()+" | prepared | claim"),store.pending());
      store.finish(winner,winner.state().changes(),true);
      assertTrue(store.pending().isEmpty());
      assertNotEquals(winner.receipt(),store.prepare("Alice","retry").receipt());
    }
 }
 @Test void unrelatedDatabaseErrorIsNotReportedAsPending() throws Exception {
    sql("CREATE TRIGGER reject_insert BEFORE INSERT ON test_tool_operations BEGIN SELECT RAISE(ABORT, 'test trigger failure'); END");
    var error=assertThrows(SQLException.class,() -> store.prepare("Alice","claim"));
    assertFalse(error instanceof OperationStore.PendingOperation);
    assertTrue(error.getMessage().contains("test trigger failure"));
    assertTrue(store.pending().isEmpty());
 }
 @Test void concurrentDoubleFinishCommitsOnlyOnce() throws Exception {
    sql("INSERT INTO test_maildata VALUES ('Alice','kit',10)");var op=store.prepare("Alice","mail");var delta=new PlayerSnapshot.Changes("Alice",Map.of(),Map.of("kit",-3));
    try(var pool=Executors.newFixedThreadPool(2)) {var a=pool.submit(() -> {store.finish(op,delta,true);return true;});var b=pool.submit(() -> {store.finish(op,delta,true);return true;});assertTrue(a.get(5,TimeUnit.SECONDS));assertTrue(b.get(5,TimeUnit.SECONDS));}
    assertEquals(7,number("SELECT num FROM test_maildata"));
 }
 @Test void rejectedNegativeBalanceKeepsReceiptAndRollsBackClaim() throws Exception {
    var op=store.prepare("Alice","mail");assertThrows(SQLException.class,() -> store.finish(op,new PlayerSnapshot.Changes("Alice",Map.of("kit",new PlayerSnapshot.Claim("false",0)),Map.of("kit",-1)),true));
    assertEquals(0,number("SELECT COUNT(*) FROM test_player"));assertEquals(1,store.pending().size());
 }
 @Test void cdkRedemptionAndMailAreAtomicAndSingleUse() throws Exception {
    sql("INSERT INTO test_cdk VALUES ('CODE','kit','Available')");
    try(var c=store.connection()) {c.setAutoCommit(false);MailTransactions.redeem(c,"test_",true,"CODE","Alice",Set.of("kit"));c.commit();}
    try(var c=store.connection()) {c.setAutoCommit(false);assertThrows(SQLException.class,() -> MailTransactions.redeem(c,"test_",true,"CODE","Bob",Set.of("kit")));c.rollback();}
    assertEquals(1,number("SELECT SUM(num) FROM test_maildata"));
 }
 @Test void overflowRollsBackCdkNuclearization() throws Exception {
    sql("INSERT INTO test_cdk VALUES ('CODE','kit','Available')");sql("INSERT INTO test_maildata VALUES ('Alice','kit',60000)");
    try(var c=store.connection()) {c.setAutoCommit(false);assertThrows(SQLException.class,() -> MailTransactions.redeem(c,"test_",true,"CODE","Alice",Set.of("kit")));c.rollback();}
    assertEquals(1,number("SELECT COUNT(*) FROM test_cdk WHERE status='Available'"));assertEquals(60000,number("SELECT num FROM test_maildata"));
 }
 @Test void concurrentCdkClaimCreditsExactlyOnePlayer() throws Exception {
    sql("INSERT INTO test_cdk VALUES ('RACE','kit','Available')");var start=new CountDownLatch(1);
    try(var pool=Executors.newFixedThreadPool(2)) {
        List<Future<Boolean>> results=new ArrayList<>();
        for(String name:List.of("Alice","Bob")) results.add(pool.submit(() -> {
            start.await();try(var c=store.connection()) {c.setAutoCommit(false);try {MailTransactions.redeem(c,"test_",true,"RACE",name,Set.of("kit"));c.commit();return true;}catch(SQLException expected) {c.rollback();return false;}}
        }));
        start.countDown();int successes=0;for(var result:results) if(result.get(5,TimeUnit.SECONDS)) successes++;assertEquals(1,successes);
    }
    assertEquals(1,number("SELECT SUM(num) FROM test_maildata"));assertEquals(0,number("SELECT COUNT(*) FROM test_cdk WHERE status='Available'"));
 }
 @Test void mismatchedReceiptCannotChangeOtherPlayer() throws Exception {
    var op=store.prepare("Alice","mail");assertThrows(SQLException.class,() -> store.finish(op,new PlayerSnapshot.Changes("Bob",Map.of(),Map.of("kit",5)),true));assertEquals(0,number("SELECT COUNT(*) FROM test_maildata"));
 }
 @Test void recordBoundRejectsOversizedPlayerWithoutLeakingPreparedLock() throws Exception {
    try(var c=store.connection();var s=c.prepareStatement("INSERT INTO test_player VALUES ('Alice',?,'true',1)")) {c.setAutoCommit(false);for(int i=0;i<4097;i++) {s.setString(1,"kit"+i);s.addBatch();}s.executeBatch();c.commit();}
    assertThrows(SQLException.class,() -> store.prepare("Alice","view"));assertTrue(store.pending().isEmpty());
 }
 @Test void tenThousandDetachedOperationsDoNotAccumulatePlayerState() throws Exception {
    PlayerSnapshot snapshots=new PlayerSnapshot();
    for(int i=0;i<10000;i++) {var state=new PlayerSnapshot.State("Player"+i);snapshots.install(state);snapshots.setKitToFile(state.player,"kit","true",2);snapshots.remove(state.player,state);}
    assertEquals(0,snapshots.size());
 }
 @Test void unresolvedAuditedClaimCannotBeBypassedByRename() throws Exception {
    var y=new org.bukkit.configuration.file.YamlConfiguration();y.set("Times",1);y.set("AuditIP",true);
    new cn.wekyjay.www.wkkit.kit.Kit("auditUnknown","Gift","CHEST",null,y);
    try {
      String uuid=UUID.randomUUID().toString();
      var original=store.prepare("BeforeCrash","claim:auditUnknown",uuid,"127.0.0.1");
      var renamed=store.prepare("AfterRename","claim:auditUnknown",uuid,"127.0.0.1");
      assertEquals(0,renamed.state().claims.get("auditUnknown").times());
      store.finish(renamed,renamed.state().changes(),true);
      store.finish(original,original.state().changes(),false);
      var again=store.prepare("AnotherRename","claim:auditUnknown",uuid,"127.0.0.1");
      assertEquals(0,again.state().claims.get("auditUnknown").times());
      store.finish(again,again.state().changes(),true);
    } finally {cn.wekyjay.www.wkkit.kit.Kit.getKits().removeIf(k->k.getKitname().equals("auditUnknown"));}
 }
 @Test void auditedOnceOnlyClaimSurvivesRenameAndRejectionRetainsRetry() throws Exception {
    var y=new org.bukkit.configuration.file.YamlConfiguration();y.set("Times",1);y.set("AuditIP",true);
    new cn.wekyjay.www.wkkit.kit.Kit("auditOnce","Gift","CHEST",null,y);
    try {
      String uuid=UUID.randomUUID().toString();
      var denied=store.prepare("Alice","claim:auditOnce",uuid,"127.0.0.1");
      store.finish(denied,denied.state().changes(),true);
      assertEquals(1,number("SELECT COUNT(*) FROM test_claim_audit WHERE status='rejected'"));
      var op=store.prepare("Alice","claim:auditOnce",uuid,"127.0.0.1");
      var data=new PlayerSnapshot();data.install(op.state());data.setKitToFile("Alice","auditOnce","false",0);
      store.finish(op,op.state().changes(),true);
      assertEquals(1,number("SELECT COUNT(*) FROM test_claim_audit WHERE status='claimed'"));
      var renamed=store.prepare("Renamed","claim:auditOnce",uuid,"127.0.0.2");
      assertEquals(0,renamed.state().claims.get("auditOnce").times());
      store.finish(renamed,renamed.state().changes(),true);
      var other=store.prepare("Bob","claim:auditOnce",UUID.randomUUID().toString(),"127.0.0.1");
      assertFalse(other.state().claims.containsKey("auditOnce"));
      store.finish(other,other.state().changes(),true);
    } finally {cn.wekyjay.www.wkkit.kit.Kit.getKits().removeIf(k->k.getKitname().equals("auditOnce"));}
 }
}
