---
navigation:
  parent: neural/neural-index.md
  title: Example Setup
  icon: aenpu:neural_pattern
  position: 80
categories:
- neural processing
---

# Example Setup

This walks through automating something with several steps, for example the
<ItemLink id="aenpu:neural_processor" /> itself.

1. **Plan it.** Open a <ItemLink id="aenpu:neural_encoding_terminal" />, choose the target and an amount. Check the
   tree: switch recipes where you want another machine, and stop branches you already supply some other way.
2. **Encode it.** Make sure the network has a <ItemLink id="aenpu:blank_neural_pattern" />, press **Encode** and take
   the <ItemLink id="aenpu:neural_pattern" /> out of the Output slot.
3. **Insert it.** Put the pattern into a <ItemLink id="aenpu:neural_cortex" />. The Sub-patterns list now shows every
   step in red, because no bus handles them yet.
4. **Connect the machines.** Run a cable from the Cortex's side of the network to each machine the plan uses, here
   <ItemLink id="ae2:inscriber" />s and a <ItemLink id="ae2:charger" />. Put a <ItemLink id="aenpu:synapse_bus" /> on
   each one, facing the machine.
5. **Select the steps.** In each bus, tick the steps for its machine. **auto** on the recipe type is the quickest
   way. If a machine takes some ingredients only on certain faces, set the bus's insert side.
6. **Craft.** Request the item in a terminal. The steps in the Cortex turn from red to normal as buses take them, and
   the job runs through all the machines.

Tips:

* Add a second machine with its own bus to the same steps and the Cortex uses both in turn.
* A step that stays red has no bus. Click it in the Cortex to see which buses handle the others.
* Keep a second Cortex on its own cable branch, so every bus reaches only one Cortex.
