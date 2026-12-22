package city.jiujiu.tool.internal.nbtapi;

import com.mojang.authlib.GameProfile;

import city.jiujiu.tool.internal.nbtapi.utils.GameprofileUtil;
import city.jiujiu.tool.internal.nbtapi.utils.MinecraftVersion;
import city.jiujiu.tool.internal.nbtapi.utils.nmsmappings.ObjectCreator;
import city.jiujiu.tool.internal.nbtapi.utils.nmsmappings.ReflectionMethod;

public class NBTGameProfile {

    /**
     * Convert a GameProfile to NBT. The NBT then can be modified or be stored
     * 
     * @param profile
     * @return A NBTContainer with all the GameProfile data
     */
    @Deprecated
    public static NBTCompound toNBT(GameProfile profile) {
        if(MinecraftVersion.isAtLeastVersion(MinecraftVersion.MC1_20_R4)) {
            return (NBTCompound) GameprofileUtil.writeGameProfile(NBT.createNBTObject(), profile);
        }
        return new NBTContainer(ReflectionMethod.GAMEPROFILE_SERIALIZE.run(null,
                ObjectCreator.NMS_NBTTAGCOMPOUND.getInstance(), profile));
    }

    /**
     * Reconstructs a GameProfile from a NBTCompound
     * 
     * @param compound Has to contain GameProfile data
     * @return The reconstructed GameProfile
     */
    @Deprecated
    public static GameProfile fromNBT(NBTCompound compound) {
        if(MinecraftVersion.isAtLeastVersion(MinecraftVersion.MC1_20_R4)) {
            return GameprofileUtil.readGameProfile(compound);
        }
        return (GameProfile) ReflectionMethod.GAMEPROFILE_DESERIALIZE.run(null,
                NBTReflectionUtil.getToCompount(compound.getCompound(), compound));
    }

}
