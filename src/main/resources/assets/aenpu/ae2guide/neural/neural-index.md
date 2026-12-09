---
navigation:
  title: Applied Neural Processing
  icon: aenpu:neural_processor
  position: 80
---

# Applied Neural Processing

<Row gap="12">
<ItemImage id="aenpu:neural_processor" scale="3" />
<ItemImage id="aenpu:neural_pattern" scale="3" />
<BlockImage id="aenpu:neural_cortex" scale="3" />
<ItemImage id="aenpu:synapse_bus" scale="3" />
</Row>

Applied Neural Processing plans whole recipe trees for you. You pick a target item, fluid or gas, and a terminal
works out every step down to the raw materials. Each step can be switched to another recipe or stopped. The result
becomes [patterns](ae2:items-blocks-machines/patterns.md) for your
[autocrafting](ae2:ae2-mechanics/autocrafting.md): either many normal AE2 patterns, or a single Neural Pattern
that carries the whole tree.

## How it fits together

1. **Plan** the tree in a <ItemLink id="aenpu:neural_planning_terminal" /> or a
   <ItemLink id="aenpu:neural_encoding_terminal" />.
2. The Planning Terminal encodes **one normal pattern per step**. Put them into normal
   <ItemLink id="ae2:pattern_provider" />s.
3. The Encoding Terminal encodes **one <ItemLink id="aenpu:neural_pattern" />** that holds every step.
4. A <ItemLink id="aenpu:neural_cortex" /> takes Neural Patterns and offers every step to the network as a normal
   pattern. The crafting CPU plans the job as usual.
5. A <ItemLink id="aenpu:synapse_bus" /> sits on each machine. It takes the steps you select, pushes the ingredients
   into the machine and pulls the results back into the network. No import bus is needed.

Recipes come from JEI when it is installed, so machines of other mods work without extra support. Without JEI the
terminals still know crafting, smelting, stonecutting, the <ItemLink id="ae2:inscriber" /> and the
<ItemLink id="ae2:charger" />.

## Getting started

Everything needs the <ItemLink id="aenpu:neural_processor" />. Its chain starts with a
<ItemLink id="aenpu:neural_crystal" />.

## Pages

<CategoryIndex category="neural processing" />
