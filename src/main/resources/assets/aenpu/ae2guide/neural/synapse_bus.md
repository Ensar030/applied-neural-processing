---
navigation:
  parent: neural/neural-index.md
  title: Synapse Bus
  icon: aenpu:synapse_bus
  position: 70
categories:
- neural processing
item_ids:
- aenpu:synapse_bus
---

# Synapse Bus

<ItemImage id="aenpu:synapse_bus" scale="4" />

The Synapse Bus connects a machine to a <ItemLink id="aenpu:neural_cortex" />. Place it on the cable at the machine,
facing the machine. It needs a [channel](ae2:ae2-mechanics/channels.md).

<Recipe id="aenpu:crafting/synapse_bus" />

For every step it handles, the bus

1. pushes all ingredients into the machine at once,
2. watches the machine for the results, and
3. pulls them back into the network, where the crafting CPU picks them up.

No import bus, pipe or interface is needed. Items and fluids work everywhere; gases work when Applied Mekanistics is
installed.

## Choosing steps

Right-click the bus to open it. It lists the steps of **its** Cortex, grouped by recipe type (the machine).

* Tick single steps, or a whole group at once.
* **auto** takes every step of that type, including ones added to the Cortex later.
* The search field filters the list.

A bus only belongs to the Cortex it reaches along the cables without passing another Cortex. If it reaches two
Cortexes, its light turns red, the window explains it, and the bus stops until you separate the cable branches.

## Settings

The toolbar on the left has:

* **Blocking mode**: when on, the bus waits while the machine still holds ingredients of one of its steps.
* **Insert into / Extract from**: which side of the machine is used. "Auto" tries the side touching the bus first,
  then the machine's other sides. Click to cycle, right-click to go back. Useful for machines with sided slots, such as
  a furnace that takes fuel from the side.
* **Highlight**: outlines the machine and the Cortexes in the world for 10 seconds.

## Waiting results

The status line shows what the bus is still waiting for. A result that no crafting job needs any more, for example a
byproduct that never came, is forgotten after 5 minutes without movement. **Clear** forgets them right away.

## Upgrades

* <ItemLink id="ae2:speed_card" /> (up to 4): pulls results back faster.
* <ItemLink id="ae2:capacity_card" /> (up to 2): more steps pushed per tick, 1, then 8, then 64.

## Crafting steps

Crafting table recipes run in a <ItemLink id="ae2:molecular_assembler" />. Put a Synapse Bus on the assembler and
select the crafting steps. Several assemblers, each with its own bus, work in parallel.
