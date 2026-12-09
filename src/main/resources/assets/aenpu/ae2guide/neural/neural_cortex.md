---
navigation:
  parent: neural/neural-index.md
  title: Neural Cortex
  icon: aenpu:neural_cortex
  position: 60
categories:
- neural processing
item_ids:
- aenpu:neural_cortex
---

# Neural Cortex

<BlockImage id="aenpu:neural_cortex" scale="6" />

The Neural Cortex is the pattern provider for <ItemLink id="aenpu:neural_pattern" />s. It holds **9 Neural
Patterns** and offers every step inside them to the network as a normal pattern. The
[crafting CPU](ae2:items-blocks-machines/crafting_cpu_multiblock.md) plans and runs the job as usual. Every
intermediate product becomes craftable on its own, too.

<Recipe id="aenpu:crafting/neural_cortex" />

The Cortex does not touch any machine itself. It hands each step to a <ItemLink id="aenpu:synapse_bus" /> that has
selected it, and takes turns between buses that selected the same step, so several machines of one kind work in
parallel. If no bus has selected a step, the CPU waits.

## The window

* **9 pattern slots.** Only Neural Patterns fit. Normal patterns belong in a
  <ItemLink id="ae2:pattern_provider" />.
* **Priority**, like on the pattern provider.
* **Show plan**: the small pyramid button at each slot opens the plan stored in that pattern, read-only.
* **Sub-patterns**: every step of the inserted patterns with the buses that handle it. Red means no bus has selected
  it yet; "busy" means all its buses are working. Hover a step to see where its buses are, and click it to outline
  them in the world for 10 seconds.

## Several Cortexes

A network can have as many Cortexes as you like. Each bus belongs to the Cortex it reaches along the cables without
passing another Cortex. Keep the cable branches of different Cortexes apart. A bus that reaches two Cortexes turns its
light red and stops until you separate them.
