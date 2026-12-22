package city.jiujiu.tool.kit;

import cn.wekyjay.www.wkkit.data.playerdata.PlayerData;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Only detached data, never Player, Inventory or JDBC resources. */
public final class PlayerSnapshot implements PlayerData {
    public record Claim(String data,int times) {}
    public record Changes(String player,Map<String,Claim> claims,Map<String,Integer> mail) {}
    public static final class State {
        public final String player;
        public final Map<String,Claim> claims=new ConcurrentHashMap<>();
        public final Map<String,Integer> mail=new ConcurrentHashMap<>();
        public final Map<String,Integer> originalMail=new ConcurrentHashMap<>();
        private final Map<String,Claim> changedClaims=new HashMap<>();
        private final Map<String,Integer> changedMail=new HashMap<>();
        public State(String player) { this.player=player; }
        public synchronized Changes changes() {
            Map<String,Integer> deltas=new HashMap<>();
            changedMail.forEach((k,v) -> deltas.put(k,Math.subtractExact(v,originalMail.getOrDefault(k,0))));
            return new Changes(player,new HashMap<>(changedClaims),deltas);
        }
    }
    private final com.github.benmanes.caffeine.cache.Cache<String,State> display=com.github.benmanes.caffeine.cache.Caffeine.newBuilder().maximumSize(512).expireAfterAccess(java.time.Duration.ofMinutes(2)).build();
    private final Set<String> refreshing=ConcurrentHashMap.newKeySet();
    public State display(String name) {
        State active=states.get(name);if(active!=null) return active;
        State cached=display.getIfPresent(name);
        if(cached==null && refreshing.size()<256 && refreshing.add(name)) {
            try { TaskScheduler.runTaskAsynchronously(() -> { try { display.put(name,cn.wekyjay.www.wkkit.WkKit.getWkKit().operationStore().read(name)); } catch(Exception ignored) {} finally {refreshing.remove(name);} }); }
            catch(RuntimeException ignored) {refreshing.remove(name);}
        }
        return cached;
    }
    public void invalidateDisplay(String name) { display.invalidate(name); }
    private final Map<String,State> states=new ConcurrentHashMap<>();
    public void install(State state) { states.put(state.player,state); }
    public void remove(String player,State expected) { states.remove(player,expected); display.invalidate(player); }
    public int size() { return states.size(); }
    public void clear() { states.clear();display.invalidateAll();refreshing.clear(); }
    private State state(String player) {
        State s=states.get(player);
        if (s==null) throw new IllegalStateException("玩家礼包数据尚未加载，请重新操作");
        return s;
    }
    private static int defaultTimes(String key) {var kit=cn.wekyjay.www.wkkit.kit.Kit.getKit(key);return kit==null || kit.getTimes()==null ? -1 : kit.getTimes();}
    public void setKitToFile(String p,String k,String data,int count) {
        State s=state(p); synchronized(s) { Claim c=new Claim(data,count); s.claims.put(k,c); s.changedClaims.put(k,c); }
    }
    public void delKitToFile(String p,String k) { State s=state(p); synchronized(s) { s.claims.remove(k); s.changedClaims.put(k,null); } }
    public void setKitData(String p,String k,String data) { State s=state(p); synchronized(s) { Claim old=s.claims.get(k); setKitToFile(p,k,data,old==null ? defaultTimes(k) : old.times()); } }
    public void setKitTime(String p,String k,int count) { State s=state(p); synchronized(s) { Claim old=s.claims.get(k); setKitToFile(p,k,old==null ? "true" : old.data(),count); } }
    public List<String> getKits(String p) { State s=state(p); synchronized(s) { return new ArrayList<>(s.claims.keySet()); } }
    public String getKitData(String p,String k) { State s=state(p); synchronized(s) { Claim c=s.claims.get(k); return c==null ? null : c.data(); } }
    public Integer getKitTime(String p,String k) { State s=state(p); synchronized(s) { Claim c=s.claims.get(k); return c==null ? null : c.times(); } }
    public Boolean contain_Kit(String p,String k) { State s=state(p); synchronized(s) { return s.claims.containsKey(k); } }
    public Boolean contain_Kit(String p) { State s=state(p); synchronized(s) { return !s.claims.isEmpty(); } }
    public void setMailToFile(String p,String k,int n) { setMailNum(p,k,n); }
    public void delMailToFile(String p,String k) { setMailNum(p,k,0); }
    public void setMailNum(String p,String k,int n) {
        if(n<0) throw new IllegalArgumentException("邮箱数量不能为负数");
        State s=state(p); synchronized(s) { if(n==0) s.mail.remove(k); else s.mail.put(k,n); s.changedMail.put(k,n); }
    }
    public List<String> getMailKits(String p) { State s=state(p); synchronized(s) { return new ArrayList<>(s.mail.keySet()); } }
    public Integer getMailKitNum(String p,String k) { State s=state(p); synchronized(s) { return s.mail.getOrDefault(k,0); } }
    public Boolean contain_Mail(String p,String k) { State s=state(p); synchronized(s) { return s.mail.getOrDefault(k,0)>0; } }
    public Boolean contain_Mail(String p) { State s=state(p); synchronized(s) { return !s.mail.isEmpty(); } }
}
