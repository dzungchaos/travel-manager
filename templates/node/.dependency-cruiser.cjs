/**
 * Architecture rules for Node/React/Vue apps (dependency-cruiser), checked by pipeline/check-node.sh.
 * Copy to the app folder and add the devDependency `dependency-cruiser`.
 * Add feature-boundary rules that match the design (see the example at the bottom).
 * Protected: humans change these rules, not the AI.
 */
module.exports = {
  forbidden: [
    {
      name: 'no-circular',
      comment: 'Circular imports make modules impossible to understand or test on their own.',
      severity: 'error',
      from: {},
      to: { circular: true },
    },
    {
      name: 'not-to-unresolvable',
      comment: 'Every import must resolve (catches imports of packages or files that do not exist).',
      severity: 'error',
      from: {},
      to: { couldNotResolve: true },
    },
    {
      name: 'no-non-package-json',
      comment: 'Only import packages declared in package.json.',
      severity: 'error',
      from: {},
      to: { dependencyTypes: ['npm-no-pkg', 'npm-unknown'] },
    },
    {
      name: 'not-to-test',
      comment: 'Production code must not import test code.',
      severity: 'error',
      from: { pathNot: '\\.(spec|test)\\.[cm]?[jt]sx?$' },
      to: { path: '\\.(spec|test)\\.[cm]?[jt]sx?$' },
    },
    {
      name: 'not-to-dev-dep',
      comment: 'Production code must not use devDependencies.',
      severity: 'error',
      from: { path: '^src', pathNot: '\\.(spec|test)\\.[cm]?[jt]sx?$' },
      to: { dependencyTypes: ['npm-dev'], dependencyTypesNot: ['type-only'] },
    },
    // Example feature boundary: features talk to each other only through their public index file.
    // {
    //   name: 'features-only-via-index',
    //   severity: 'error',
    //   from: { path: '^src/features/([^/]+)/' },
    //   to: { path: '^src/features/([^/]+)/.+', pathNot: ['^src/features/$1/', '^src/features/[^/]+/index\\.[jt]s$'] },
    // },
  ],
  options: {
    doNotFollow: { path: 'node_modules' },
    tsPreCompilationDeps: true,
    tsConfig: { fileName: 'tsconfig.json' },
  },
};
