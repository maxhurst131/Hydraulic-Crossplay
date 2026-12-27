package org.geysermc.hydraulic.entity;

import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.WaterAnimal;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import org.geysermc.hydraulic.mixin.entity.SynchedDataAccessor;

/**
 * Pick the closest supported wire type using the actual entity's base class. The
 * shared ancestor also bounds the only metadata indices safe for both classes.
 */
record EntityShape(EntityType<?> target, Class<? extends Entity> shared) {
    int fields() {
        return SynchedDataAccessor.hydraulic$registry().getCount(shared);
    }

    static EntityShape forEntity(Entity entity, EntityType<?> type) {
        return switch (entity) {
            case null -> new EntityShape(byCategory(type), Entity.class);
            case ItemEntity ignored -> new EntityShape(EntityTypes.ITEM, ItemEntity.class);
            case ArmorStand ignored -> new EntityShape(EntityTypes.ARMOR_STAND, ArmorStand.class);
            case AbstractMinecart ignored -> new EntityShape(EntityTypes.MINECART, AbstractMinecart.class);
            case AbstractChestBoat ignored -> new EntityShape(EntityTypes.OAK_CHEST_BOAT, AbstractChestBoat.class);
            case AbstractBoat ignored -> new EntityShape(EntityTypes.OAK_BOAT, AbstractBoat.class);
            case AbstractArrow ignored -> new EntityShape(EntityTypes.ARROW, AbstractArrow.class);
            case ThrowableItemProjectile ignored -> new EntityShape(EntityTypes.SNOWBALL, ThrowableItemProjectile.class);
            case Projectile ignored -> new EntityShape(EntityTypes.SNOWBALL, Projectile.class);
            case AbstractHorse ignored -> new EntityShape(EntityTypes.HORSE, AbstractHorse.class);
            case AbstractVillager ignored -> new EntityShape(EntityTypes.VILLAGER, AbstractVillager.class);
            case AbstractIllager ignored -> new EntityShape(EntityTypes.PILLAGER, AbstractIllager.class);
            case AbstractGolem ignored -> new EntityShape(EntityTypes.IRON_GOLEM, AbstractGolem.class);
            case AbstractSkeleton ignored -> new EntityShape(EntityTypes.SKELETON, AbstractSkeleton.class);
            case Zombie ignored -> new EntityShape(EntityTypes.ZOMBIE, Zombie.class);
            case Spider ignored -> new EntityShape(EntityTypes.SPIDER, Spider.class);
            case Slime ignored -> new EntityShape(EntityTypes.SLIME, Slime.class);
            case AbstractFish ignored -> new EntityShape(EntityTypes.COD, AbstractFish.class);
            case Squid ignored -> new EntityShape(EntityTypes.SQUID, Squid.class);
            case WaterAnimal ignored -> new EntityShape(EntityTypes.SQUID, Mob.class);
            case Bat ignored -> new EntityShape(EntityTypes.BAT, Bat.class);
            case Chicken ignored -> new EntityShape(EntityTypes.CHICKEN, Chicken.class);
            case Bee ignored -> new EntityShape(EntityTypes.BEE, Bee.class);
            case Parrot ignored -> new EntityShape(EntityTypes.PARROT, Parrot.class);
            case Monster mob -> new EntityShape(flying(mob) ? EntityTypes.PHANTOM : EntityTypes.ZOMBIE, Mob.class);
            case TamableAnimal mob when flying(mob) -> new EntityShape(EntityTypes.PARROT, TamableAnimal.class);
            case TamableAnimal mob when type.getWidth() < 1.35f -> new EntityShape(EntityTypes.WOLF, TamableAnimal.class);
            case Animal mob when flying(mob) -> new EntityShape(EntityTypes.PARROT, Animal.class);
            case Animal ignored -> new EntityShape(landAnimal(type), Animal.class);
            case AgeableMob ignored -> new EntityShape(landAnimal(type), AgeableMob.class);
            case Mob mob -> new EntityShape(flying(mob) ? EntityTypes.BAT : mobType(type), Mob.class);
            case LivingEntity ignored -> new EntityShape(EntityTypes.ARMOR_STAND, LivingEntity.class);
            default -> new EntityShape(byCategory(type), Entity.class);
        };
    }

    private static boolean flying(Mob mob) {
        return mob.getNavigation() instanceof FlyingPathNavigation;
    }

    static EntityType<?> byCategory(EntityType<?> type) {
        return type.getCategory() == net.minecraft.world.entity.MobCategory.MISC ? EntityTypes.ARMOR_STAND : mobType(type);
    }

    private static EntityType<?> mobType(EntityType<?> type) {
        return switch (type.getCategory()) {
            case MONSTER -> EntityTypes.ZOMBIE;
            case AMBIENT -> EntityTypes.BAT;
            case WATER_AMBIENT -> EntityTypes.COD;
            case WATER_CREATURE, UNDERGROUND_WATER_CREATURE -> EntityTypes.SQUID;
            case AXOLOTLS -> EntityTypes.AXOLOTL;
            case CREATURE -> landAnimal(type);
            default -> EntityTypes.VILLAGER;
        };
    }

    private static EntityType<?> landAnimal(EntityType<?> type) {
        if (type.getHeight() > 1.85f && type.getWidth() > 1.1f) return EntityTypes.CAMEL;
        if (type.getHeight() < 0.65f) return EntityTypes.RABBIT;
        if (type.getHeight() < 1.15f) return EntityTypes.PIG;
        return EntityTypes.COW;
    }
}
