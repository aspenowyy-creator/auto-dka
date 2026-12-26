team leave @a[team=zielony]
team leave @a[team=czerwony]
execute as @a if items entity @s container.* minecraft:gold_nugget run team join zielony @s
execute as @a if items entity @s weapon.offhand minecraft:gold_nugget run team join zielony @s
execute as @a if items entity @s container.* minecraft:golden_axe run team join czerwony @s
execute as @a if items entity @s weapon.offhand minecraft:golden_axe run team join czerwony @s
effect give @a[team=zielony] minecraft:glowing 1 0 true
effect give @a[team=czerwony] minecraft:glowing 1 0 true
