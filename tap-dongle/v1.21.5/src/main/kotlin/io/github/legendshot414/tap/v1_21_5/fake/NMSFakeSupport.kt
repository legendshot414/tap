/*
 * Copyright (C) 2023 Monun
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.github.legendshot414.tap.v1_21_5.fake

import com.destroystokyo.paper.profile.ProfileProperty
import com.mojang.authlib.GameProfile
import com.mojang.authlib.properties.Property
import io.github.legendshot414.tap.fake.FakeSkinParts
import io.github.legendshot414.tap.fake.FakeSupport
import io.github.legendshot414.tap.v1_21_5.protocol.NMSPacketContainer
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import net.minecraft.server.level.ClientInformation
import net.minecraft.server.level.ServerEntity
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.item.ItemEntity
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.CraftServer
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftEntity
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.*
import org.bukkit.inventory.ItemStack
import java.util.*

/**
 * @author Nemo
 */
class NMSFakeSupport : FakeSupport {

    override fun getNetworkId(entity: Entity): Int {
        entity as CraftEntity

        return BuiltInRegistries.ENTITY_TYPE.getId(entity.handle.type)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Entity> createEntity(entityClass: Class<out Entity>, world: World): T {
        return NMSEntityTypes.findType(entityClass).run {
            val nmsWorld = (world as CraftWorld).handle
            this.create(nmsWorld,
                null,
                BlockPos.ZERO,
                EntitySpawnReason.COMMAND,
                false,
                false)?.bukkitEntity as T
        }
    }

    override fun isInvisible(entity: Entity): Boolean {
        entity as CraftEntity
        val nmsEntity = entity.handle

        return nmsEntity.isInvisible
    }

    override fun setInvisible(entity: Entity, invisible: Boolean) {
        entity as CraftEntity
        val nmsEntity = entity.handle

        nmsEntity.isInvisible = invisible
    }

    private val nmsPoses = net.minecraft.world.entity.Pose.values()
    override fun setPose(entity: Entity, pose: Pose) {
        (entity as CraftEntity).handle.pose = nmsPoses[pose.ordinal]
    }

    override fun setLocation(
        entity: Entity,
        loc: Location
    ) {
        entity as CraftEntity
        val nmsEntity = entity.handle

        loc.run {
            nmsEntity.setLevel((world as CraftWorld).handle)
            nmsEntity.snapTo(x, y, z, yaw, pitch)
        }
    }

    /**
     * 탑승할 객체로부터 탑승자의 상대적 y좌표를 얻는 함수입니다.
     *
     * @param entity 탑승할 객체
     * @return 탑승자의 상대적 y좌표
     * */
    override fun getMountedYOffset(entity: Entity): Double {
        entity as CraftEntity

        val nmsEntity = entity.handle
        val passenger = nmsEntity.passengers.firstOrNull() ?: return 0.0

        return nmsEntity.getPassengerRidingPosition(passenger).y
    }

    override fun getYOffset(entity: Entity): Double {
        return 0.0
    }

    /* Modified */
    /**
     * 서버의 플레이어들에게 보낼 객체 생성 패킷을 생성합니다.
     * @param entity 객체를 입력합니다
     * @return 생성된 객체 스폰 패킷
     * */
    override fun createSpawnPacket(entity: Entity): Array<NMSPacketContainer> {
        val packets = arrayListOf<NMSPacketContainer>()
        entity as CraftEntity
        if (entity is Player) {
            packets.add(
                NMSPacketContainer(
                    ClientboundPlayerInfoUpdatePacket(
                        ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                        entity.handle as ServerPlayer
                    )
                )
            )
        }
        val nmsEntity = entity.handle
        val serverLevel = nmsEntity.level() as net.minecraft.server.level.ServerLevel

        val serverEntity = ServerEntity(serverLevel, nmsEntity, 0, false, {}, { _, _->}, emptySet())

        packets.add(NMSPacketContainer(nmsEntity.getAddEntityPacket(serverEntity)))


        return packets.toTypedArray()
    }

    override fun createFallingBlock(blockData: BlockData): FallingBlock {
        val entity =
            FallingBlockEntity(
                (Bukkit.getWorlds().first() as CraftWorld).handle,
                0.0,
                0.0,
                0.0,
                (blockData as CraftBlockData).state
            )

        return entity.bukkitEntity as FallingBlock
    }

    override fun createItemEntity(item: ItemStack): Item {
        val entity =
            ItemEntity(
                (Bukkit.getWorlds().first() as CraftWorld).handle,
                0.0,
                0.0,
                0.0,
                CraftItemStack.asNMSCopy(item)
            )
        entity.setNeverPickUp()

        return entity.bukkitEntity as Item
    }
/**
 * 서버 안 플레이어들에게 보낼 플레이어 객체를 생성합니다.
 * @param name 소환할 플레이어 이름
 * @param profileProperties 프로파일 속성값
 * @param skinParts 보이게 할 스킨 부분
 * @param uniqueId 고유 식별자
 * */
    override fun createPlayerEntity(
        name: String,
        profileProperties: Set<ProfileProperty>,
        skinParts: FakeSkinParts,
        uniqueId: UUID
    ): Player {
        val player = ServerPlayer(
            (Bukkit.getServer() as CraftServer).handle.server,
            (Bukkit.getWorlds().first() as CraftWorld).handle,
            GameProfile(uniqueId, name).apply {
                for (property in profileProperties) {
                    val propertyName = property.name
                    properties.put(propertyName, Property(propertyName, property.value, property.signature))
                }
            }, ClientInformation.createDefault()
        )

        player.entityData.set(
            ServerPlayer.DATA_PLAYER_MODE_CUSTOMISATION,
            skinParts.raw.toByte()
        )

        return player.bukkitEntity
    }

    override fun setSkinParts(player: Player, raw: Int) {
        (player as CraftPlayer).handle.apply {
            entityData.set(ServerPlayer.DATA_PLAYER_MODE_CUSTOMISATION, raw.toByte())
        }
    }
}