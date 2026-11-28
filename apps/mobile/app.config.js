module.exports = ({ config }) => ({
  ...config,
  web: {
    ...config.web,
    output: process.env.CHARGESHARE_E2E_SINGLE_PAGE === 'true' ? 'single' : config.web?.output,
  },
});
