package cn.wekyjay.www.wkkit.invholder;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class EditKitHolder implements InventoryHolder{
    private java.time.Instant confirmation;
    private long expires;

    public void arm(java.time.Instant currentEnd) {
        confirmation = currentEnd;
        expires = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
    }

    public java.time.Instant consume() {
        var expected = confirmation;
        confirmation = null;
        return System.nanoTime() < expires ? expected : null;
    }

	@Override
	public Inventory getInventory() {
		return null;
	}

}
