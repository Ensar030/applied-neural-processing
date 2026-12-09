---
navigation:
  parent: neural/neural-index.md
  title: Neural Processor
  icon: aenpu:neural_processor
  position: 20
categories:
- neural processing
item_ids:
- aenpu:neural_processor
- aenpu:neural_processor_press
- aenpu:printed_neural_circuit
---

# Neural Processor

<Row gap="12">
<ItemImage id="aenpu:neural_processor_press" scale="4" />
<ItemImage id="aenpu:printed_neural_circuit" scale="4" />
<ItemImage id="aenpu:neural_processor" scale="4" />
</Row>

The Neural Processor is the component of every device in this mod. It is made in the <ItemLink id="ae2:inscriber" />
like the AE2 [processors](ae2:items-blocks-machines/processors.md), but it needs its own press and costs a
<ItemLink id="aenpu:charged_neural_crystal" /> each time.

## The press

The Neural Processor Press is pressed from a Calculation and an Engineering
[press](ae2:items-blocks-machines/presses.md) around a Charged Neural Crystal. Both presses are used up, so make
copies of them first.

<Recipe id="aenpu:inscriber/neural_processor_press" />

Like the AE2 presses, the Neural Processor Press is never used up. Copy it with an iron block:

<Recipe id="aenpu:inscriber/neural_processor_press_copy" />

## The circuit

<Recipe id="aenpu:inscriber/printed_neural_circuit" />

## The processor

<Recipe id="aenpu:inscriber/neural_processor" />

The steps are the same as for the AE2 processors, so an inscriber setup like the one in
[processor automation](ae2:example-setups/processor-automation.md) works here too.
