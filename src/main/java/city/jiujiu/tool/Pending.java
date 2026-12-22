package city.jiujiu.tool;

import java.util.HashMap;
import java.util.UUID;

// Only map operations under this monitor; never schedule or run game code under it.
final class Pending {
    record Key(UUID id, String command) {}
    private final HashMap<Key,Object> entries = new HashMap<>();
    private boolean closed;
    synchronized Object reserve(Key key) {
        if (closed || entries.containsKey(key)) return null;
        Object ticket = new Object();
        entries.put(key,ticket);
        return ticket;
    }
    synchronized boolean active(Key key,Object ticket) { return entries.get(key)==ticket; }
    synchronized void release(Key key,Object ticket) { entries.remove(key,ticket); }
    synchronized void forget(UUID id,String command) { entries.remove(new Key(id,command)); }
    synchronized void close() { closed=true; entries.clear(); }
}
