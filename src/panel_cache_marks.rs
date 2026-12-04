//! Fast journal intersection for cached Properties panels.
use std::collections::HashSet;

use rbx_dom_weak::types::Ref;
use rustudio_core::doc::Mark;

/// Whether a journal change invalidates values shown for the selection.
/// Keep the Vec scan for small products; index once when both sides are large.
pub(super) fn has_relevant_change(marks: &[Mark], selection: &[Ref]) -> bool {
    const LINEAR_WORK_LIMIT: usize = 256;
    if marks.len().saturating_mul(selection.len()) <= LINEAR_WORK_LIMIT {
        return marks.iter().any(|mark| match *mark {
            Mark::Prop(r, _) => selection.contains(&r),
            Mark::Tree(_) => true,
        });
    }

    let selected: HashSet<Ref> = selection.iter().copied().collect();
    marks.iter().any(|mark| match *mark {
        Mark::Prop(r, _) => selected.contains(&r),
        Mark::Tree(_) => true,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn reference(marks: &[Mark], selection: &[Ref]) -> bool {
        marks.iter().any(|mark| match *mark {
            Mark::Prop(r, _) => selection.contains(&r),
            Mark::Tree(_) => true,
        })
    }

    #[test]
    fn indexed_and_linear_paths_match_vec_membership() {
        let refs: Vec<_> = (0..32).map(|_| Ref::new()).collect();
        let props: Vec<_> = refs
            .iter()
            .copied()
            .map(|r| Mark::Prop(r, "Name".into()))
            .collect();
        // Empty/small products use the original scan; 16x32 and 32x32
        // cross the indexing threshold, including hits and misses.
        for selection in [
            vec![],
            refs[..4].to_vec(),
            refs[8..24].to_vec(),
            vec![Ref::new(); 16],
            refs.clone(),
        ] {
            assert_eq!(
                has_relevant_change(&props, &selection),
                reference(&props, &selection)
            );
        }

        for at in [0, 15, 31] {
            let mut with_tree = props.clone();
            with_tree.insert(at, Mark::Tree(Ref::new()));
            assert!(has_relevant_change(&with_tree, &[]));
            assert_eq!(
                has_relevant_change(&with_tree, &refs[8..24]),
                reference(&with_tree, &refs[8..24])
            );
        }
    }
}
